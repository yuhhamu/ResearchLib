package com.yuuhamu.researchlib.core.station;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Populates/clears {@link VanillaStationScopeRegistry} (design doc §12.5) as tracked vanilla
 * stations (furnace family / campfire, see {@link VanillaStationBlocks}) are placed/broken. Both
 * event types and their exact field/getter names were verified against the real Forge 47.4.6
 * source ({@code net.minecraftforge.event.level.BlockEvent}) before being used here.
 *
 * <p>Only {@code BlockEvent.EntityPlaceEvent} fires here (not e.g. dispenser placement, which
 * doesn't post this event) — see {@link VanillaStationScopeRegistry}'s Javadoc for the deliberate
 * "unscoped = unrestricted" fail-open consequence of that gap.</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class VanillaStationPlacementHandler {

    @SubscribeEvent
    public static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (!ResearchLibServerConfig.enableVanillaFurnaceFamilyLock() && !ResearchLibServerConfig.enableVanillaCampfireLock()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!VanillaStationBlocks.isTracked(event.getPlacedBlock().getBlock())) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        VanillaStationScopeStore.recordPlacement(serverLevel, event.getPos(), scopeKey);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!VanillaStationBlocks.isTracked(event.getState().getBlock())) {
            return;
        }
        VanillaStationScopeStore.clearPlacement(serverLevel, event.getPos());
    }

    private VanillaStationPlacementHandler() {
    }
}
