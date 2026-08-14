package com.yuuhamu.researchlib.core.progress;

import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Default scope resolver (design doc §6.5): FTB Teams team id when FTB Teams is loaded and
 * resolves a team for the player; otherwise a fixed server-wide UUID, or the player's own UUID
 * if {@code per_player_scope} is enabled in server config.
 */
public final class DefaultScopeResolver implements ResearchScopeResolver {

    public static final UUID SERVER_WIDE_KEY = new UUID(0L, 0L);

    @Override
    public UUID resolveScopeKey(ServerPlayer player) {
        if (FtbTeamsScopeResolver.isLoaded()) {
            UUID teamId = FtbTeamsScopeResolver.resolveTeamId(player);
            if (teamId != null) {
                return teamId;
            }
        }
        return ResearchLibServerConfig.perPlayerScope() ? player.getUUID() : SERVER_WIDE_KEY;
    }
}
