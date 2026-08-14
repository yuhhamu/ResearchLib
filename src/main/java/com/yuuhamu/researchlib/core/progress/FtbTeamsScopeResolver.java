package com.yuuhamu.researchlib.core.progress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * FTB Teams-based scope resolver (design doc §6.5). Uses reflection against FTB Teams' public API
 * so ResearchLib does not need a hard compile-time dependency on it; returns {@code null}
 * (caller falls back to server-wide/per-player mode) if FTB Teams is not loaded or its API shape
 * does not match what we expect at runtime.
 */
public final class FtbTeamsScopeResolver {

    public static final String MOD_ID = "ftbteams";

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    public static UUID resolveTeamId(ServerPlayer player) {
        try {
            Class<?> apiClass = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
            Object api = apiClass.getMethod("api").invoke(null);
            Object manager = api.getClass().getMethod("getManager").invoke(api);
            Object team = manager.getClass().getMethod("getTeamForPlayer", UUID.class).invoke(manager, player.getUUID());
            if (team == null) {
                return null;
            }
            Method getId = team.getClass().getMethod("getTeamId");
            return (UUID) getId.invoke(team);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    private FtbTeamsScopeResolver() {
    }
}
