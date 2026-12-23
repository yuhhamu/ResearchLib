package com.yuhhamu.researchlib.core.compat.opac;

import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.player.api.IPlayerClaimInfoAPI;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.player.data.ServerPlayerData;

import java.util.UUID;

/**
 * The claim / forceload action locks on a claim transfer, which OPAC does not report to its listeners.
 * As with the listener, actions forced in claims admin mode are left alone.
 */
public final class OpacClaimTransfer {

    /** True when the transfer must not start; the players involved have been told why. */
    public static boolean refuse(IServerData<?, ?> serverData, UUID from, UUID to, UUID requester) {
        MinecraftServer server = serverData.getServer();
        ServerPlayer actor = server.getPlayerList().getPlayer(requester);
        if (actor != null && ServerPlayerData.from(actor).isClaimsAdminMode()) {
            return false;
        }
        ResourceLocation locked = null;
        if (OpacClaimLimits.isLocked(server.overworld(), to, OpacClaimLimits.CLAIM)) {
            locked = OpacClaimLimits.CLAIM;
        } else if (OpacClaimLimits.isLocked(server.overworld(), to, OpacClaimLimits.FORCELOAD)) {
            IPlayerClaimInfoAPI info = serverData.getServerClaimsManager().getPlayerInfo(from);
            if (info != null && info.getForceloadCount() > 0) {
                locked = OpacClaimLimits.FORCELOAD;
            }
        }
        if (locked == null) {
            return false;
        }
        var message = ActionLockSupport.lockedMessage(server.overworld(), OpacClaimLimits.scopeOf(to), locked);
        if (actor != null) {
            actor.sendSystemMessage(message);
        }
        ServerPlayer target = server.getPlayerList().getPlayer(to);
        if (target != null && target != actor) {
            target.sendSystemMessage(message);
        }
        return true;
    }

    private OpacClaimTransfer() {
    }
}
