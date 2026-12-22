package com.yuhhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Open Parties and Claims parties as research scopes, the counterpart of {@link FtbTeamsScopeResolver}
 * (used when FTB Teams gives no team). Reflection on the public API, so there is no compile dependency:
 * {@code OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(uuid)} returns the party or
 * null, {@code getId()} its id. Party membership is persisted, so offline players resolve too. A player
 * without a party gets {@code null} and the server-wide / per-player key applies.
 */
public final class OpacScopeResolver {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final String MOD_ID = "openpartiesandclaims";

    private static volatile Method getApiMethod;
    private static volatile Method getPartyManagerMethod;
    private static volatile Method getPartyByMemberMethod;
    private static volatile Method getIdMethod;
    private static volatile boolean apiResolved;
    private static volatile boolean apiUsable;
    private static volatile boolean lookupFailureLogged;

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    private static synchronized boolean resolveApi() {
        if (apiResolved) {
            return apiUsable;
        }
        apiResolved = true;
        try {
            getApiMethod = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI")
                    .getMethod("get", MinecraftServer.class);
            getPartyManagerMethod = getApiMethod.getReturnType().getMethod("getPartyManager");
            getPartyByMemberMethod = getPartyManagerMethod.getReturnType().getMethod("getPartyByMember", UUID.class);
            getIdMethod = getPartyByMemberMethod.getReturnType().getMethod("getId");
            apiUsable = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("research_lib: Open Parties and Claims is installed but its API does not look the "
                    + "way ResearchLib expects; parties will NOT have separate research.", e);
            apiUsable = false;
        }
        return apiUsable;
    }

    public static UUID resolvePartyId(UUID playerId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (playerId == null || server == null || !resolveApi()) {
            return null;
        }
        try {
            Object manager = getPartyManagerMethod.invoke(getApiMethod.invoke(null, server));
            Object party = getPartyByMemberMethod.invoke(manager, playerId);
            return party == null ? null : (UUID) getIdMethod.invoke(party);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!lookupFailureLogged) {
                lookupFailureLogged = true;
                LOGGER.error("research_lib: Open Parties and Claims party lookup failed; research scopes fall "
                        + "back to the server-wide / per-player key. Logged once.", e);
            }
            return null;
        }
    }

    private OpacScopeResolver() {
    }
}
