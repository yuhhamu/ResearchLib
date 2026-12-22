package com.yuhhamu.researchlib.core.progress;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;

import java.util.Optional;
import java.util.UUID;

/**
 * Default scope resolver (design doc §6.5): FTB Teams team id when FTB Teams is loaded and
 * resolves a team for the player; otherwise a fixed server-wide UUID, or the player's own UUID
 * if {@code per_player_scope} is enabled in server config.
 *
 * <p><b>§66 (2026-09-08)</b>: now keyed on a bare player UUID rather than a {@code ServerPlayer}
 * (see {@link ResearchScopeResolver}). The logic is unchanged - the previous implementation already
 * only ever used {@code player.getUUID()} - so this resolves identically for online players and
 * additionally works for the offline placer UUIDs WhoPutItThere hands back.</p>
 */
public final class DefaultScopeResolver implements ResearchScopeResolver {

    public static final UUID SERVER_WIDE_KEY = new UUID(0L, 0L);

    @Override
    public UUID resolveScopeKeyForPlayer(UUID playerId) {
        if (FtbTeamsScopeResolver.isLoaded()) {
            UUID teamId = FtbTeamsScopeResolver.resolveTeamId(playerId);
            if (teamId != null) {
                return teamId;
            }
        }
        if (OpacScopeResolver.isLoaded()) {
            UUID partyId = OpacScopeResolver.resolvePartyId(playerId);
            if (partyId != null) {
                return partyId;
            }
        }
        return ResearchLibServerConfig.perPlayerScope() ? playerId : SERVER_WIDE_KEY;
    }

    /**
     * §99: with shared progress (no FTB Teams, {@code per_player_scope=false}) everyone is in the
     * server-wide scope, so an unknown actor is too. Per-player or team progress: unknown = locked.
     */
    @Override
    public Optional<UUID> scopeForUnknownActor() {
        if (FtbTeamsScopeResolver.isLoaded() || OpacScopeResolver.isLoaded()
                || ResearchLibServerConfig.perPlayerScope()) {
            return Optional.empty();
        }
        return Optional.of(SERVER_WIDE_KEY);
    }
}
