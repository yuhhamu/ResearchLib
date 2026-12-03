package com.yuhhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * FTB Teams-based scope resolver (design doc §6.5). Uses reflection against FTB Teams' public API
 * so ResearchLib does not need a hard compile-time dependency on it; returns {@code null}
 * (caller falls back to server-wide/per-player mode) if FTB Teams is not loaded or its API shape
 * does not match what we expect at runtime.
 *
 * <p><b>§66 (2026-09-08)</b>: the primary entry point is now {@link #resolveTeamId(UUID)}. The
 * reflective call being made has always been {@code TeamManager#getTeamForPlayer(UUID)} - it takes
 * a UUID, not a player entity, and reads the team manager's persisted membership - so resolving a
 * team for an <b>offline</b> player (the case the WhoPutItThere placer migration introduced, §66)
 * needs no new API surface on FTB Teams' side, only this narrower signature on ours.</p>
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

    /**
     * §81 [23] (2026-10-31): the {@code Class.forName} + three {@code getMethod} lookups are done
     * <b>once</b> and cached, and a failure is logged <b>once</b> at ERROR.
     *
     * <p>Before this they ran on every single resolution, and a resolution is not a rare event: the
     * ETA pass resolves a scope for every online player every 10 ticks, every
     * {@code NetworkHandler#syncToScope} resolves one per online player, and the furnace/brewing
     * Mixins resolve one per tick per machine. {@code Class.forName} on a miss is especially bad -
     * it walks the whole class loader and throws, per call.</p>
     *
     * <p>The silence was the worse half: the catch swallowed every
     * {@link ReflectiveOperationException} with no log at all, so the day FTB Teams renames
     * {@code getTeamForPlayer} this method starts returning {@code null} for everyone, every scope
     * silently collapses onto {@code DefaultScopeResolver}'s server-wide key, and the only symptom is
     * "all teams suddenly share one research tree" with nothing in the log to explain it. One ERROR
     * line, once, is the whole fix - repeated lines would be 20/s per machine.</p>
     */
    private static volatile Method apiMethod;
    private static volatile Method getManagerMethod;
    private static volatile Method getTeamForPlayerMethod;
    private static volatile Method getTeamIdMethod;
    /** §81 [23]: set once the API shape has been resolved (successfully or not), so neither the
     * lookups nor the ERROR log repeat. */
    private static volatile boolean apiResolved;
    private static volatile boolean apiUsable;

    /**
     * §81 [23]: resolves and caches the FTB Teams API handles. The team OBJECT's class is not known
     * until the first successful call (FTB Teams returns an implementation type), so
     * {@code getTeamId} is resolved lazily from that instance and cached separately.
     */
    private static synchronized boolean resolveApi() {
        if (apiResolved) {
            return apiUsable;
        }
        apiResolved = true;
        try {
            Class<?> apiClass = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
            apiMethod = apiClass.getMethod("api");
            Object api = apiMethod.invoke(null);
            getManagerMethod = api.getClass().getMethod("getManager");
            Object manager = getManagerMethod.invoke(api);
            getTeamForPlayerMethod = manager.getClass().getMethod("getTeamForPlayer", UUID.class);
            apiUsable = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("research_lib: FTB Teams is installed but its API does not look the way "
                    + "ResearchLib expects (dev.ftb.mods.ftbteams.api.FTBTeamsAPI#api -> #getManager "
                    + "-> #getTeamForPlayer(UUID)). Every research scope will fall back to the "
                    + "server-wide / per-player key, i.e. teams will NOT have separate research. "
                    + "This message is logged once per server start.", e);
            apiUsable = false;
        }
        return apiUsable;
    }

    public static UUID resolveTeamId(UUID playerId) {
        if (!resolveApi()) {
            return null;
        }
        try {
            Object api = apiMethod.invoke(null);
            Object manager = getManagerMethod.invoke(api);
            Object team = getTeamForPlayerMethod.invoke(manager, playerId);
            if (team == null) {
                return null;
            }
            Method getId = getTeamIdMethod;
            if (getId == null || !getId.getDeclaringClass().isInstance(team)) {
                getId = team.getClass().getMethod("getTeamId");
                getTeamIdMethod = getId;
            }
            return (UUID) getId.invoke(team);
        // §81 [23]: ClassCastException は RuntimeException の派生なので multi-catch に並べられない
        // (「Alternatives in a multi-catch statement cannot be related by subclassing」)。RuntimeException
        // 側に含まれるので、落とすのではなく畳んでいる。
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!teamLookupFailureLogged) {
                teamLookupFailureLogged = true;
                LOGGER.error("research_lib: FTB Teams team lookup failed; research scopes fall back to "
                        + "the server-wide / per-player key. Logged once per server start.", e);
            }
            return null;
        }
    }

    /** §81 [23]: see {@link #resolveTeamId(UUID)} - one ERROR per server start, not per call. */
    private static volatile boolean teamLookupFailureLogged;

    private FtbTeamsScopeResolver() {
    }
}
