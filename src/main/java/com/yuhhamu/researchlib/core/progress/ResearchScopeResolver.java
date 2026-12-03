package com.yuhhamu.researchlib.core.progress;

import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * Resolves which "scope" (team / server-wide / per-player, design doc §6.5) a player's research
 * progress belongs to. The concrete implementation (FTB Teams detection, server-wide fallback, or
 * per-player config) is installed by {@code ResearchProgressStore} during server startup; this
 * interface lets other core packages (e.g. built-in unlock effects) resolve a player's scope key
 * without depending on the concrete provider implementation.
 *
 * <p><b>§66 (2026-09-08)</b>: the single abstract method is now the UUID-keyed
 * {@link #resolveScopeKeyForPlayer(UUID)}, with the original {@link #resolveScopeKey(ServerPlayer)}
 * kept as a thin {@code default} over it. The migration of placer tracking to WhoPutItThere (§66)
 * needs to resolve a scope from a bare player UUID recorded at some earlier time - possibly for a
 * player who is currently offline - which the {@code ServerPlayer}-only shape could not express.
 * Nothing is lost by the inversion: every existing implementation already derived everything it
 * needed from {@code player.getUUID()} alone.</p>
 */
public interface ResearchScopeResolver {

    /**
     * Resolves the scope key for a player identified only by UUID. The player need not be online:
     * FTB Teams' team lookup is by UUID against persisted team membership, and both fallbacks
     * (server-wide constant / the player's own UUID) are independent of a live player entity.
     */
    UUID resolveScopeKeyForPlayer(UUID playerId);

    default UUID resolveScopeKey(ServerPlayer player) {
        return resolveScopeKeyForPlayer(player.getUUID());
    }

    /**
     * §99 (2026-12-04, user policy 「設置者がわからないものは基本的に疑わしきは罰する」): the scope to
     * use when nobody can be named - a machine with no known placer, an item with no known thrower,
     * a fake player, an action no player did. Empty means "treat every gated thing as locked".
     * Only a resolver that maps every player to the same scope can answer, because then who it was
     * does not matter; the default here is empty.
     */
    default Optional<UUID> scopeForUnknownActor() {
        return Optional.empty();
    }

    static ResearchScopeResolver get() {
        return Holder.INSTANCE;
    }

    static void install(ResearchScopeResolver resolver) {
        Holder.INSTANCE = resolver;
    }

    final class Holder {
        private static ResearchScopeResolver INSTANCE = playerId -> {
            throw new IllegalStateException("ResearchScopeResolver not installed yet");
        };

        private Holder() {
        }
    }
}
