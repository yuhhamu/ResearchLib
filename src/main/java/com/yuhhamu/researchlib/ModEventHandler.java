package com.yuhhamu.researchlib;

import com.yuhhamu.researchlib.command.ResearchCommand;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.event.ResearchNodeRevokedEvent;
import com.yuhhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import com.yuhhamu.researchlib.core.unlock.ResearchLevelEffects;
import com.yuhhamu.researchlib.core.event.ResearchTreeSelectionFinalizedEvent;
import com.yuhhamu.researchlib.core.lock.LockIndices;
import com.yuhhamu.researchlib.core.progress.ResearchEtaTracker;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import com.yuhhamu.researchlib.core.recipe.LimitedCraftingRuleState;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.core.recipe.VanillaRecipeLockSync;
import com.yuhhamu.researchlib.core.tree.PendingWorldTreeSelection;
import com.yuhhamu.researchlib.core.tree.ResearchTreeSelectionSavedData;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import com.yuhhamu.researchlib.network.NetworkHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/** Server-side data lifecycle wiring (design doc §6.2/§6.9/§12.1): reload listener registration + client sync. */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class ModEventHandler {

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        ResearchDataManager.onAddReloadListeners(event);
    }

    /**
     * Forces {@code doLimitedCrafting} on unless disabled in config (§12.1, 2026-08-14 correction):
     * this is what makes vanilla actually withhold a crafting-table result for a recipe the player
     * hasn't been awarded yet. See {@link VanillaRecipeLockSync} for the recipe-book side of this.
     * <b>§81 (2026-10-31)</b>: the game rule now also comes back <em>off</em> when the config does -
     * see {@link #syncLimitedCraftingGameRule}.
     *
     * <p>§13.5 (now implemented, design doc addendum): also applies the pending world-creation tree
     * selection (the {@code client.ResearchTreeSelectionScreen} tab's checkbox choices, carried
     * across via {@link PendingWorldTreeSelection}) into this world's {@link
     * ResearchTreeSelectionSavedData} exactly once, before anything else in this method reads tree
     * state - see {@link #applyPendingWorldCreationTreeSelection}.</p>
     *
     * <p>§15.5 (2026-08-15新設): also fires {@link ResearchTreeSelectionFinalizedEvent} once, with
     * every registered {@code research_tree}'s resolved enable state for this session - see that
     * event class's Javadoc. Now that §13.5's world-creation tab exists, this correctly fires right
     * after that one-time selection (if any) was just applied for a fresh world, though it still
     * remains a per-server-start event rather than a strict once-per-world guarantee (a dedicated
     * server restarted multiple times against the same world still posts this once per restart).</p>
     */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ServerLevel overworld = event.getServer().overworld();
        applyPendingWorldCreationTreeSelection(overworld);
        syncLimitedCraftingGameRule(event.getServer(), overworld);

        // §52: build the lock indices once at server start, right after the world's tree
        // selection is settled. OnDatapackSyncEvent (the other rebuild site) only fires on a player
        // login or /reload, so without this a freshly started server has empty indices until
        // somebody joins - which left console-side tooling (/research ...) and any player-less
        // gate (e.g. BlockEvent.PortalSpawnEvent) looking at "nothing is gated".
        LockIndices.rebuildAll(overworld);
        // §53: diagnostic pass - reports science_pack_cost entries no loaded lab tier can ever
        // process (design doc §47.3), which used to fail completely silently.
        ResearchDataManager.warnAboutSciencePackCosts();

        Map<ResourceLocation, Boolean> resolvedTreeStates = new LinkedHashMap<>();
        for (ResourceLocation treeId : ResearchDataManager.trees().keySet()) {
            resolvedTreeStates.put(treeId, ResearchTreeState.isTreeEnabled(overworld, treeId));
        }
        MinecraftForge.EVENT_BUS.post(new ResearchTreeSelectionFinalizedEvent(overworld, resolvedTreeStates));
    }

    /**
     * §81 (2026-10-31): {@code doLimitedCrafting} を config に<b>追従させる</b>(以前は片道だった)。
     *
     * <p>以前は {@code enable_vanilla_crafting_table_lock=true} のとき起動時にゲームルールを
     * 強制ONにするだけで、戻す処理が一切なかった。config を false に戻しても ゲームルールは
     * {@code true} のまま残り、しかも「どのノードにもゲートされていないレシピ」をレシピ本へ
     * 配る {@link VanillaRecipeLockSync} が走らなくなるため、<b>大量の普通のレシピが
     * クラフト不能</b>になるという、原因がまったく分からない壊れ方をしていた。</p>
     *
     * <p>管理者が自分で {@code /gamerule doLimitedCrafting true} にしている場合を壊さないよう、
     * 「ResearchLib が ON にした」という事実を {@link LimitedCraftingRuleState}(ワールドごとに
     * 永続化)に記録し、<b>自分が ON にしたものだけ</b>を OFF に戻す。config は2回の起動の間に
     * 変わりうるので、メモリ上のフラグでは足りない。</p>
     */
    private static void syncLimitedCraftingGameRule(net.minecraft.server.MinecraftServer server, ServerLevel overworld) {
        GameRules.BooleanValue rule = server.getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);
        LimitedCraftingRuleState state = LimitedCraftingRuleState.get(overworld);
        if (ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            if (!rule.get()) {
                rule.set(true, server);
                state.setForcedByMod(true);
            }
            return;
        }
        if (state.forcedByMod()) {
            if (rule.get()) {
                rule.set(false, server);
            }
            state.setForcedByMod(false);
        }
    }

    /**
     * §13.1/§13.4/§13.5: consumes {@link PendingWorldTreeSelection} - the client-only world-creation
     * screen's checkbox choices, carried into this same-JVM integrated server for singleplayer -
     * exactly once, only for a truly fresh world (its {@link ResearchTreeSelectionSavedData} has no
     * explicit entries yet). A dedicated server, a singleplayer world being reloaded in a later
     * session, or a world whose creation skipped the tab entirely, all correctly no-op here (see
     * {@link PendingWorldTreeSelection}'s Javadoc for why each case is safe).
     */
    private static void applyPendingWorldCreationTreeSelection(ServerLevel overworld) {
        if (!PendingWorldTreeSelection.hasPending()) {
            return;
        }
        ResearchTreeSelectionSavedData data = ResearchTreeSelectionSavedData.get(overworld);
        if (!data.isEmpty()) {
            // Not this world's first start after all (or something else already wrote explicit
            // entries first) - §13.1 decides once, never again. Discard rather than risk applying a
            // stale/unrelated choice on top of an already-decided world.
            PendingWorldTreeSelection.consume();
            return;
        }
        PendingWorldTreeSelection.consume().forEach(data::setExplicit);
    }

    /**
     * §69 (F-4): drives the research completion estimator. The tracker itself only does real work
     * once every couple of seconds (see {@code ResearchEtaTracker#tick}); this handler is just the
     * clock, so the per-tick cost here is a modulo.
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ResearchEtaTracker.tick(event.getServer());
        }
    }

    /** §69 (F-4): the estimator's caches are per-server-instance state (machine reports and the
     * per-player "last snapshot sent" map); a singleplayer world exited and re-entered in the same
     * JVM must not inherit either. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ResearchEtaTracker.clear();
        com.yuhhamu.researchlib.core.spec.SpecResolver.reset(); // §96
    }

    /** §13.9/§15.2: registers {@code /research tree enable|disable|status} and {@code grant|revoke|reset|query}. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ResearchCommand.register(event.getDispatcher());
    }

    /** Fires on player join and after {@code /reload}; covers §6.9 sync timings (1) and (2). */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        // §52: recipe/element/action/brewing indices, filtered to this world's enabled trees.
        LockIndices.rebuildAll(event.getPlayerList().getServer().overworld());
        ServerPlayer player = event.getPlayer();
        if (player != null) {
            NetworkHandler.syncToPlayer(player);
            ResearchLevelEffects.resyncPlayer(player); // §71
        } else {
            event.getPlayerList().getPlayers().forEach(NetworkHandler::syncToPlayer);
            // §71: a /reload may have changed a node's amount_per_level, its `levels` block, or
            // removed the effect outright - converge everyone who is already online.
            event.getPlayerList().getPlayers().forEach(ResearchLevelEffects::resyncPlayer);
            // /reload: gating may have changed for everyone already online (a login re-syncs itself
            // via onPlayerLoggedIn, which fires after this event).
            LockIndices.resyncAllRecipeBooks(event.getPlayerList().getServer());
        }
    }

    /** Baseline + already-unlocked-recipe re-sync for a returning player (§12.1, see VanillaRecipeLockSync). */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            VanillaRecipeLockSync.syncPlayer(player);
        }
        // §71 (F-7): level-scaled player bonuses are push state (see ResearchLevelEffects) - a
        // returning player has to have them re-established from the scope's current levels.
        ResearchLevelEffects.resyncPlayer(player);
    }

    /**
     * §71 (F-7): a respawned {@code ServerPlayer} is a brand new entity whose attribute instances do
     * not carry over the permanent modifiers of the old one, so every level-scaled bonus has to be
     * re-applied here or it silently disappears on death.
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ResearchLevelEffects.resyncPlayer(player);
        }
    }

    /**
     * §52 (2026-09-08): vanilla's {@code recipes/*} advancements re-award a gated recipe the moment
     * the player obtains one of its ingredients ({@code AdvancementRewards#grant} →
     * {@code awardRecipesByKey}), which would silently defeat the {@code doLimitedCrafting} gate for
     * exactly the recipes a player is about to try crafting. {@code AdvancementEarnEvent} fires
     * right after the rewards are granted ({@code PlayerAdvancements#award}, verified against the
     * Forge 1.20.1-47.4.6 sources), so re-running the sync here revokes the just-awarded recipe
     * again if its research is still locked. Only advancements that actually reward recipes trigger
     * the (cheap, but O(recipes)) re-sync.
     */
    @SubscribeEvent
    public static void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (!ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation[] rewardedRecipes = event.getAdvancement().getRewards().getRecipes();
        if (rewardedRecipes == null || rewardedRecipes.length == 0) {
            return;
        }
        boolean touchesGated = false;
        for (ResourceLocation recipeId : rewardedRecipes) {
            if (ResearchRecipeIndex.isGated(recipeId)) {
                touchesGated = true;
                break;
            }
        }
        if (touchesGated) {
            VanillaRecipeLockSync.syncPlayer(player);
        }
    }

    /**
     * Defensive re-sync for every online player in the scope that just unlocked a node, independent
     * of which {@code ResearchUnlockEffect}s the node declares (§12.1).
     */
    @SubscribeEvent
    public static void onResearchNodeUnlocked(ResearchNodeUnlockedEvent event) {
        RecipeLockEpoch.bump();
        if (!ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            return;
        }
        ServerLevel overworld = event.level();
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            if (event.scopeKey().equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                VanillaRecipeLockSync.syncPlayer(player);
            }
        }
    }

    /**
     * §63: the counterpart of {@link #onResearchNodeUnlocked} - a revoked node must strip the recipes
     * it had granted back out of every affected player's recipe book, or the §12.4
     * {@code doLimitedCrafting} gate keeps letting them craft (§52.5: the recipe book is push state,
     * {@code syncPlayer} converges it to "baseline + unlocked" and revokes the rest). Same scope
     * filter and same config gate as the unlock handler; no separate notification is sent, since
     * relocking is an admin/creative operation rather than something the player achieved.
     *
     * <p>The lock <em>indices</em> ({@code LockIndices#rebuildAll}) are deliberately not rebuilt
     * here: they are derived purely from the loaded node definitions and the set of enabled trees,
     * never from progress, so a revoke cannot change them. The recipe book is the only piece of lock
     * state that is pushed rather than evaluated on demand.</p>
     */
    @SubscribeEvent
    public static void onResearchNodeRevoked(ResearchNodeRevokedEvent event) {
        RecipeLockEpoch.bump();
        if (!ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            return;
        }
        ServerLevel overworld = event.level();
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            if (event.scopeKey().equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                VanillaRecipeLockSync.syncPlayer(player);
            }
        }
    }

    /**
     * §15.3: sends the one-shot unlock toast notification to every online player in the unlocking
     * scope, unless the node opts out via {@code display.silent}. Deliberately a separate handler
     * from {@link #onResearchNodeUnlocked} above - the notification is a display-only concern and
     * must not be gated behind {@code enable_vanilla_crafting_table_lock} (an unrelated feature
     * toggle for the recipe-book/crafting-grid integration).
     */
    /**
     * §71 (F-7): converges every level-scaled player bonus of the unlocking scope. Deliberately its
     * own handler rather than a line inside {@link #onResearchNodeUnlocked}: that one is gated behind
     * {@code enable_vanilla_crafting_table_lock}, an unrelated feature toggle, and a levelled bonus
     * must apply whether or not recipe locking is switched on. The same handler covers revokes.
     */
    @SubscribeEvent
    public static void onResearchNodeUnlockedApplyLevelEffects(ResearchNodeUnlockedEvent event) {
        ResearchLevelEffects.resyncScope(event.level(), event.scopeKey());
    }

    /** §71: the counterpart of the above - a revoked node's bonus has to come back off. */
    @SubscribeEvent
    public static void onResearchNodeRevokedApplyLevelEffects(ResearchNodeRevokedEvent event) {
        ResearchLevelEffects.resyncScope(event.level(), event.scopeKey());
    }

    @SubscribeEvent
    public static void onResearchNodeUnlockedNotify(ResearchNodeUnlockedEvent event) {
        ResearchNode node = ResearchDataManager.nodes().get(event.nodeId());
        if (node == null || node.display().silent()) {
            return;
        }
        ServerLevel overworld = event.level();
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            if (event.scopeKey().equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                NetworkHandler.sendNodeUnlockToast(player, event.nodeId());
            }
        }
    }

    private ModEventHandler() {
    }
}
