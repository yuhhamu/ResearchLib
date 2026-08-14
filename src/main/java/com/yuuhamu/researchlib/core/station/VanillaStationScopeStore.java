package com.yuuhamu.researchlib.core.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;
import java.util.UUID;

/**
 * Thin static wrapper over {@link VanillaStationScopeRegistry} (design doc §12.5), mirroring
 * {@code ResearchProgressStore}'s role for {@code ResearchProgressSavedData}: callers work with a
 * block's own {@link ServerLevel} + {@link BlockPos}; the overworld-anchored storage and {@link
 * GlobalPos} keying are hidden here.
 */
public final class VanillaStationScopeStore {

    public static void recordPlacement(ServerLevel level, BlockPos pos, UUID scopeKey) {
        registry(level).record(GlobalPos.of(level.dimension(), pos.immutable()), scopeKey);
    }

    public static void clearPlacement(ServerLevel level, BlockPos pos) {
        registry(level).clear(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    public static Optional<UUID> resolveScope(ServerLevel level, BlockPos pos) {
        return registry(level).get(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    private static VanillaStationScopeRegistry registry(ServerLevel level) {
        return VanillaStationScopeRegistry.get(level.getServer().overworld());
    }

    private VanillaStationScopeStore() {
    }
}
