package com.yuuhamu.researchlib.core.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;
import java.util.UUID;

/**
 * Thin static wrapper over {@link MachineScopeRegistry} (generalized 2026-08-14, design doc §12.7,
 * from the vanilla-only {@code VanillaStationScopeStore}, §12.5), mirroring
 * {@code ResearchProgressStore}'s role for {@code ResearchProgressSavedData}: callers work with a
 * block's own {@link ServerLevel} + {@link BlockPos}; the overworld-anchored storage and
 * {@link GlobalPos} keying are hidden here. Mod-agnostic — any compat module's Mixin/handler can use
 * this directly.
 */
public final class MachineScopeStore {

    public static void recordPlacement(ServerLevel level, BlockPos pos, UUID scopeKey) {
        registry(level).record(GlobalPos.of(level.dimension(), pos.immutable()), scopeKey);
    }

    public static void clearPlacement(ServerLevel level, BlockPos pos) {
        registry(level).clear(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    public static Optional<UUID> resolveScope(ServerLevel level, BlockPos pos) {
        return registry(level).get(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    private static MachineScopeRegistry registry(ServerLevel level) {
        return MachineScopeRegistry.get(level.getServer().overworld());
    }

    private MachineScopeStore() {
    }
}
