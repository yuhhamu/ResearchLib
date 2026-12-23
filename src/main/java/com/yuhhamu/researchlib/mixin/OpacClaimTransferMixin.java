package com.yuhhamu.researchlib.mixin;

import com.mojang.authlib.GameProfile;
import com.yuhhamu.researchlib.core.compat.opac.OpacClaimTransfer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.player.config.IPlayerConfig;

import java.util.UUID;

/**
 * Open Parties and Claims: {@code /oclaims transfer} moves claims and forceload marks without asking the
 * claim action listeners, so a locked player could receive them. Both the direct and the accepted path
 * start here.
 */
@Pseudo
@Mixin(targets = "xaero.pac.common.server.claims.command.ClaimsTransferCommand", remap = false)
public abstract class OpacClaimTransferMixin {

    @Inject(method = "startTransfer", at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseLockedTransfer(GameProfile from, GameProfile to, IPlayerConfig fromConfig,
            IPlayerConfig toConfig, UUID requester, IServerData<?, ?> serverData, CallbackInfo ci) {
        if (OpacClaimTransfer.refuse(serverData, from.getId(), to.getId(), requester)) {
            ci.cancel();
        }
    }
}
