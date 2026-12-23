package com.yuhhamu.researchlib.core.compat.opac;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import org.slf4j.Logger;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.event.api.v2.OPACServerAddonRegisterEvent;
import xaero.pac.common.server.claims.action.listener.api.IClaimActionListenerAPI;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverride;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverrideType;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

import java.util.UUID;

/**
 * The {@code openpartiesandclaims:claim} and {@code openpartiesandclaims:forceload} action locks,
 * through OPAC's addon API: every claim and forceload (commands, map screen, API) asks the registered
 * listeners first. Unclaim and unforceload are never refused, and OPAC skips listeners for actions
 * forced by claims admin mode. Only call {@link #register} when OPAC is loaded.
 */
public final class OpacClaimActions {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void register() {
        try {
            MinecraftForge.EVENT_BUS.addListener((OPACServerAddonRegisterEvent event) -> {
                event.getContext().getClaimActionListenerManagerAPI().register(new Listener());
                OpacClaimLimits.listenerRegistered = true;
            });
        } catch (RuntimeException | LinkageError e) {
            LOGGER.error("research_lib: Open Parties and Claims' claim action API does not look the way "
                    + "ResearchLib expects; locked players get a claim / forceload limit of 0 instead.", e);
        }
    }

    private static final class Listener implements IClaimActionListenerAPI {

        @Override
        public String getName() {
            return "research_lib";
        }

        @Override
        public ClaimActionPermissionOverride overrideClaimingActionPermission(UUID owner, ResourceLocation dimension,
                int x, int z, ClaimingAction action, IServerClaimsManagerAPI manager,
                ClaimActionPermissionOverride current, MinecraftServer server) {
            ResourceLocation id = action == ClaimingAction.CLAIM ? OpacClaimLimits.CLAIM
                    : action == ClaimingAction.FORCELOAD ? OpacClaimLimits.FORCELOAD : null;
            if (id == null || !OpacClaimLimits.isLocked(server.overworld(), owner, id)) {
                return current;
            }
            return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID,
                    ActionLockSupport.lockedMessage(server.overworld(), OpacClaimLimits.scopeOf(owner), id));
        }

        @Override
        public void handleSuccessfulClaimingAction(UUID owner, ResourceLocation dimension, int x, int z,
                ClaimingAction action, IServerClaimsManagerAPI manager, MinecraftServer server) {
        }
    }

    private OpacClaimActions() {
    }
}
