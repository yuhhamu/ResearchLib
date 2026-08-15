package com.yuuhamu.researchlib;

import com.yuuhamu.researchlib.command.ResearchCommand;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import com.yuuhamu.researchlib.core.event.ResearchTreeSelectionFinalizedEvent;
import com.yuuhamu.researchlib.core.lock.ResearchActionIndex;
import com.yuuhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuuhamu.researchlib.core.recipe.VanillaRecipeLockSync;
import com.yuuhamu.researchlib.core.tree.ResearchTreeState;
import com.yuuhamu.researchlib.network.NetworkHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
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
     *
     * <p>§15.5 (2026-08-15新設): also fires {@link ResearchTreeSelectionFinalizedEvent} once, with
     * every registered {@code research_tree}'s resolved enable state for this session - see that
     * event class's Javadoc for why server-start (rather than a true world-creation-time hook) is
     * the firing point until §13.5's world-creation tab exists.
     */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        if (ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            event.getServer().getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING).set(true, event.getServer());
        }

        ServerLevel overworld = event.getServer().overworld();
        Map<ResourceLocation, Boolean> resolvedTreeStates = new LinkedHashMap<>();
        for (ResourceLocation treeId : ResearchDataManager.trees().keySet()) {
            resolvedTreeStates.put(treeId, ResearchTreeState.isTreeEnabled(overworld, treeId));
        }
        MinecraftForge.EVENT_BUS.post(new ResearchTreeSelectionFinalizedEvent(overworld, resolvedTreeStates));
    }

    /** §13.9/§15.2: registers {@code /research tree enable|disable|status} and {@code grant|revoke|reset|query}. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ResearchCommand.register(event.getDispatcher());
    }

    /** Fires on player join and after {@code /reload}; covers §6.9 sync timings (1) and (2). */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ResearchRecipeIndex.rebuild();
        ResearchElementIndex.rebuild(); // §14.3: research_lib:element locks rebuilt alongside recipe locks
        ResearchActionIndex.rebuild(); // §14.4: research_lib:action locks rebuilt alongside recipe/element locks
        ServerPlayer player = event.getPlayer();
        if (player != null) {
            NetworkHandler.syncToPlayer(player);
        } else {
            event.getPlayerList().getPlayers().forEach(NetworkHandler::syncToPlayer);
        }
    }

    /** Baseline + already-unlocked-recipe re-sync for a returning player (§12.1, see VanillaRecipeLockSync). */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (ResearchLibServerConfig.enableVanillaCraftingTableLock() && event.getEntity() instanceof ServerPlayer player) {
            VanillaRecipeLockSync.syncPlayer(player);
        }
    }

    /**
     * Defensive re-sync for every online player in the scope that just unlocked a node, independent
     * of which {@code ResearchUnlockEffect}s the node declares (§12.1).
     */
    @SubscribeEvent
    public static void onResearchNodeUnlocked(ResearchNodeUnlockedEvent event) {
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
