package com.yuuhamu.researchlib.core.progress;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Resolves which "scope" (team / server-wide / per-player, design doc §6.5) a player's research
 * progress belongs to. The concrete implementation (FTB Teams detection, server-wide fallback, or
 * per-player config) is installed by {@code ResearchProgressStore} during server startup; this
 * interface lets other core packages (e.g. built-in unlock effects) resolve a player's scope key
 * without depending on the concrete provider implementation.
 */
public interface ResearchScopeResolver {

    UUID resolveScopeKey(ServerPlayer player);

    static ResearchScopeResolver get() {
        return Holder.INSTANCE;
    }

    static void install(ResearchScopeResolver resolver) {
        Holder.INSTANCE = resolver;
    }

    final class Holder {
        private static ResearchScopeResolver INSTANCE = player -> {
            throw new IllegalStateException("ResearchScopeResolver not installed yet");
        };

        private Holder() {
        }
    }
}
