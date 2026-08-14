package com.yuuhamu.researchlib.core.compat;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Populates/clears {@link MachineScopeRegistry} as any block registered in
 * {@link TrackedMachineBlocks} is placed/broken. Generalized 2026-08-14 (design doc §12.7) from the
 * vanilla-only {@code VanillaStationPlacementHandler} (§12.5): this handler no longer knows or cares
 * which mod a tracked block belongs to, so future compat modules (Mekanism, §12.8 planning, etc.)
 * get placer-scope tracking for free by registering their blocks into
 * {@link TrackedMachineBlocks} — no changes needed here.
 *
 * <p>Both event types and their exact field/getter names were verified against the real Forge
 * 47.4.6 source ({@code net.minecraftforge.event.level.BlockEvent}) when this was first written for
 * the vanilla-only version (§12.5); the event wiring itself is unchanged by this generalization.</p>
 *
 * <p>Unlike the vanilla-only version, this handler does <b>not</b> gate recording on any particular
 * compat module's own enable/disable config toggle — recording a scope is cheap (a single map write
 * on block place/break, not a per-tick cost) and toggling one compat module's lock on/off later
 * should not silently lose placement history for blocks it already tracked. Each compat module's own
 * craft-gate is responsible for consulting its own config toggle before actually restricting
 * anything (see {@code core.compat.vanilla.VanillaStationCraftGate} for the reference
 * implementation).</p>
 *
 * <p>Only {@code BlockEvent.EntityPlaceEvent} fires here (not e.g. dispenser placement, which
 * doesn't post this event) — see {@link MachineScopeRegistry}'s Javadoc for the deliberate
 * "unscoped = unrestricted" fail-open consequence of that gap.</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class MachinePlacementHandler {

    @SubscribeEvent
    public static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!TrackedMachineBlocks.isTracked(event.getPlacedBlock().getBlock())) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        MachineScopeStore.recordPlacement(serverLevel, event.getPos(), scopeKey);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!TrackedMachineBlocks.isTracked(event.getState().getBlock())) {
            return;
        }
        MachineScopeStore.clearPlacement(serverLevel, event.getPos());
    }

    private MachinePlacementHandler() {
    }
}
