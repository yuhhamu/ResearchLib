package com.yuhhamu.researchlib.core.compat.fluxnetworks;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import com.yuhhamu.researchlib.core.lock.ResearchActionIndex;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import sonar.fluxnetworks.common.connection.FluxNetwork;
import sonar.fluxnetworks.common.device.TileFluxDevice;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Flux Networks action locks that keep applying after the setting was made: judged by who placed the
 * device and who owns its network, either of them being locked is enough.
 */
public final class FluxLocks {

    public static final ResourceLocation WIRELESS_CHARGING = new ResourceLocation("fluxnetworks", "wireless_charging");
    public static final ResourceLocation CHUNK_LOADING = new ResourceLocation("fluxnetworks", "chunk_loading");
    public static final ResourceLocation CREATE_NETWORK = new ResourceLocation("fluxnetworks", "create_network");

    public static boolean isLockedFor(TileFluxDevice device, ResourceLocation actionId) {
        if (!(device.getLevel() instanceof ServerLevel level) || !gated(actionId)) {
            return false;
        }
        if (isLockedForOwner(level, device.getOwnerUUID(), actionId)) {
            return true;
        }
        FluxNetwork network = device.getNetwork();
        return network.isValid() && isLockedForOwner(level, network.getOwnerUUID(), actionId);
    }

    /** Tells {@code viewer} which research the device's owner is missing. */
    public static void notify(TileFluxDevice device, @Nullable Player viewer, ResourceLocation actionId) {
        if (viewer == null || !(device.getLevel() instanceof ServerLevel level)) {
            return;
        }
        UUID owner = device.getOwnerUUID();
        if (!isLockedForOwner(level, owner, actionId) && device.getNetwork().isValid()) {
            owner = device.getNetwork().getOwnerUUID();
        }
        UUID scope = scopeOf(owner);
        Component message = scope == null ? Component.translatable("research_lib.action.locked")
                : ActionLockSupport.lockedMessage(level.getServer().overworld(), scope, actionId);
        viewer.displayClientMessage(message, true);
    }

    private static boolean gated(ResourceLocation actionId) {
        return ResearchLibServerConfig.enableActionLock() && ResearchActionIndex.isActionGated(actionId);
    }

    private static boolean isLockedForOwner(ServerLevel level, @Nullable UUID owner, ResourceLocation actionId) {
        return ActionLockSupport.isActionLocked(level.getServer().overworld(), scopeOf(owner), actionId);
    }

    /** Devices placed by something other than a player keep the nil UUID. */
    @Nullable
    private static UUID scopeOf(@Nullable UUID owner) {
        return owner == null || Util.NIL_UUID.equals(owner)
                ? ResearchScopeResolver.get().scopeForUnknownActor().orElse(null)
                : ResearchScopeResolver.get().resolveScopeKeyForPlayer(owner);
    }

    private FluxLocks() {
    }
}
