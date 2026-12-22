package com.yuhhamu.researchlib.core.event;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.trigger.TriggerContext;
import com.yuhhamu.researchlib.network.NetworkHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;

/**
 * Handles Factorio-style "研究トリガー" unlocks (design doc §6.10, ユーザー要望 2026-08-14; extended by
 * §70/F-6, 2026-09-10): a research node whose JSON declares a {@code trigger} instead of a currency
 * {@code cost} (§6.2) unlocks the instant a player performs the matching action, independent of the
 * single-selection research queue (§6.4) — mirroring how Factorio 2.0's trigger technologies
 * (FFF-376) unlock outside the lab queue entirely, and existing for the same reason: to guarantee
 * ordering ("you cannot research oil processing before you have ever seen crude oil").
 *
 * <p>Every handler here builds a {@link TriggerContext} and calls the one {@link #fire} method,
 * which asks every loaded trigger whether it matches. Adding a trigger kind is therefore one new
 * {@code TriggerContext} record plus one {@code @SubscribeEvent} here — no dispatch table to keep
 * in sync. Unlocking itself goes through {@code ResearchProgressStore#unlockViaTrigger}, i.e. the
 * exact same {@code applyUnlockEffects} path a currency unlock takes (§52 lock-index rebuild +
 * recipe-book resync, §15.3 toast, {@code ResearchNodeUnlockedEvent}), so a trigger unlock and an
 * ordinary one are indistinguishable downstream.</p>
 *
 * <p>The block/entity handlers subscribe at {@link EventPriority#LOWEST}: Forge's event bus does
 * not deliver a cancelled event to a listener that didn't ask for cancelled events, so running last
 * means an action blocked by anything else — notably ResearchLib's own §14.4 action locks — never
 * counts as having been performed.</p>
 *
 * <p>Node count is expected to stay small, so this iterates {@link ResearchDataManager#nodes()} per
 * action rather than maintaining a reverse index — consistent with the rest of this codebase's
 * "don't over-engineer for scale" style (see {@code ResearchRecipeIndex}, which IS indexed, but
 * only because it is queried from the JEI render loop rather than from a one-shot player action).</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class TriggerUnlockHandler {

    /** Set while Carry On asks for permission to lift a block with a {@code BreakEvent}; server thread only. */
    private static boolean lifting;

    public static <T> T withoutMining(java.util.function.Supplier<T> action) {
        boolean previous = lifting;
        lifting = true;
        try {
            return action.get();
        } finally {
            lifting = previous;
        }
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        fireItem(event.getEntity(), TriggerContext.ItemAction.CRAFT, event.getCrafting());
    }

    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        fireItem(event.getEntity(), TriggerContext.ItemAction.PICKUP, event.getStack());
    }

    /** §70 (F-6): furnace/blast furnace/smoker result slot taken by a player. */
    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        fireItem(event.getEntity(), TriggerContext.ItemAction.SMELT, event.getSmelting());
    }

    /** §70 (F-6): Factorio's "mine this entity" trigger technology, translated to a block break. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockMined(BlockEvent.BreakEvent event) {
        if (lifting) {
            return;
        }
        fire(event.getPlayer(), new TriggerContext.BlockContext(TriggerContext.BlockAction.MINE, event.getState()));
    }

    /** §70 (F-6): placement, via the plain Forge event rather than WhoPutItThere's
     * {@code PlacementRecordedEvent} — see {@code PlaceBlockTrigger}'s Javadoc for why. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player) {
            fire(player, new TriggerContext.BlockContext(TriggerContext.BlockAction.PLACE, event.getPlacedBlock()));
        }
    }

    /** §70 (F-6): a kill credited to a player, including indirect ones (arrows: {@code getEntity()}
     * is the shooter, {@code getDirectEntity()} the projectile). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Player player) {
            fire(player, new TriggerContext.EntityKillContext(event.getEntity().getType()));
        }
    }

    /** §70 (F-6): the unlock-side counterpart of the §14.4 {@code nether_portal_creation} action
     * lock. Fires only on an actual dimension change, never for a player already standing there. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        fire(event.getEntity(), new TriggerContext.DimensionContext(event.getTo()));
    }

    private static void fireItem(Player player, TriggerContext.ItemAction action, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        fire(player, new TriggerContext.ItemContext(action, stack));
    }

    private static void fire(Player player, TriggerContext context) {
        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.getServer() == null) {
            return; // several of these fire on both logical sides; only the server owns progress (§6.9)
        }
        // §81 (2026-10-31): Forge の FakePlayer も `instanceof ServerPlayer` を通る。Create の
        // 収穫機や各種自動化ブロックの行動をトリガー達成として数えると、per_player_scope=true や
        // FTB Teams 環境ではフェイクプレイヤーのUUIDで解決された無関係なスコープに解禁が入る。
        // 「実際にプレイヤーがやった」ことだけを解禁条件にするのが §6.10 の趣旨なので無視する
        // (ロック側は ActionLockEventHandler がサーバー全体スコープで判定する)。
        if (serverPlayer instanceof FakePlayer) {
            return;
        }
        ServerLevel overworld = serverPlayer.getServer().overworld();
        // §6.5: the acting player's own scope key (team / server-wide / per-player, per config).
        // Unlike ActionLockEventHandler#onPortalSpawn - which has no player at all and has to fall
        // back to the server-wide key - every trigger event here carries a real ServerPlayer, so
        // the scope resolver can be used as intended with no approximation.
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(serverPlayer);

        boolean anyUnlocked = false;
        for (Map.Entry<ResourceLocation, ResearchNode> entry : ResearchDataManager.nodes().entrySet()) {
            ResearchNode node = entry.getValue();
            if (node.trigger().isEmpty() || !node.trigger().get().matches(context)) {
                continue;
            }
            if (ResearchProgressStore.unlockViaTrigger(overworld, scopeKey, entry.getKey())) {
                anyUnlocked = true;
            }
        }
        if (anyUnlocked) {
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
    }

    private TriggerUnlockHandler() {
    }
}
