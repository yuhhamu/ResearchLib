package com.yuhhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/**
 * FTB Teams-based scope resolver (design doc §6.5). Uses reflection against FTB Teams' public API
 * so ResearchLib does not need a hard compile-time dependency on it; returns {@code null}
 * (caller falls back to server-wide/per-player mode) if FTB Teams is not loaded, its team manager
 * is not loaded yet, or its API shape does not match what we expect at runtime.
 *
 * <p>§100 (2026-12-04): FTB Teams 2001.x (Minecraft 1.20.1) has
 * {@code FTBTeamsAPI.api().getManager().getTeamForPlayerID(UUID)} returning
 * {@code Optional<Team>}, and {@code Team#getTeamId()} gives the team the player is effectively in
 * (their party, else their own player team). The old lookup asked for {@code getTeamForPlayer(UUID)},
 * which 2001.x does not have, so teams never got separate research. Methods are looked up on the
 * public API interfaces, not on FTB Teams' implementation classes.</p>
 */
public final class FtbTeamsScopeResolver {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final String MOD_ID = "ftbteams";

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    public static UUID resolveTeamId(ServerPlayer player) {
        return resolveTeamId(player.getUUID());
    }

    private static volatile Method apiMethod;
    private static volatile Method isManagerLoadedMethod;
    private static volatile Method getManagerMethod;
    private static volatile Method getTeamForPlayerIdMethod;
    private static volatile Method getTeamIdMethod;
    /** Set once the API shape has been resolved (successfully or not), so the lookups and the ERROR log do not repeat. */
    private static volatile boolean apiResolved;
    private static volatile boolean apiUsable;
    private static volatile boolean teamLookupFailureLogged;

    private static synchronized boolean resolveApi() {
        if (apiResolved) {
            return apiUsable;
        }
        apiResolved = true;
        try {
            Class<?> apiClass = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
            apiMethod = apiClass.getMethod("api");
            Class<?> apiInterface = apiMethod.getReturnType();
            isManagerLoadedMethod = apiInterface.getMethod("isManagerLoaded");
            getManagerMethod = apiInterface.getMethod("getManager");
            Class<?> managerInterface = Class.forName("dev.ftb.mods.ftbteams.api.TeamManager");
            getTeamForPlayerIdMethod = managerInterface.getMethod("getTeamForPlayerID", UUID.class);
            getTeamIdMethod = Class.forName("dev.ftb.mods.ftbteams.api.Team").getMethod("getTeamId");
            apiUsable = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("research_lib: FTB Teams is installed but its API does not look the way "
                    + "ResearchLib expects (FTBTeamsAPI.api().getManager().getTeamForPlayerID(UUID) -> "
                    + "Optional<Team>, Team#getTeamId()). Research scopes fall back to the server-wide / "
                    + "per-player key, i.e. teams will NOT have separate research. Logged once per server start.", e);
            apiUsable = false;
        }
        return apiUsable;
    }

    public static UUID resolveTeamId(UUID playerId) {
        if (playerId == null || !resolveApi()) {
            return null;
        }
        try {
            Object api = apiMethod.invoke(null);
            if (api == null || !(Boolean) isManagerLoadedMethod.invoke(api)) {
                return null;
            }
            Object manager = getManagerMethod.invoke(api);
            Optional<?> team = (Optional<?>) getTeamForPlayerIdMethod.invoke(manager, playerId);
            return team.isPresent() ? (UUID) getTeamIdMethod.invoke(team.get()) : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!teamLookupFailureLogged) {
                teamLookupFailureLogged = true;
                LOGGER.error("research_lib: FTB Teams team lookup failed; research scopes fall back to "
                        + "the server-wide / per-player key. Logged once per server start.", e);
            }
            return null;
        }
    }

    private FtbTeamsScopeResolver() {
    }
}
