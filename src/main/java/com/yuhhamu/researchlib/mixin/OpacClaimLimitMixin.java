package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.opac.OpacClaimLimits;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Open Parties and Claims: research adds to the claim and forceload limits. Every check and the map
 * screen go through these four methods (the public API's implementation).
 */
@Pseudo
@Mixin(targets = "xaero.pac.common.server.claims.ServerClaimsManager", remap = false)
public abstract class OpacClaimLimitMixin {

    @Inject(method = "getPlayerFullClaimLimit(Ljava/util/UUID;)I", at = @At("RETURN"), cancellable = true)
    private void researchlib$claimClaimLimitById(UUID owner, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OpacClaimLimits.claimLimit(owner, cir.getReturnValueI()));
    }

    @Inject(method = "getPlayerFullClaimLimit(Lnet/minecraft/server/level/ServerPlayer;)I", at = @At("RETURN"), cancellable = true)
    private void researchlib$claimClaimLimitByPlayer(ServerPlayer owner, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OpacClaimLimits.claimLimit(owner.getUUID(), cir.getReturnValueI()));
    }

    @Inject(method = "getPlayerFullForceloadLimit(Ljava/util/UUID;)I", at = @At("RETURN"), cancellable = true)
    private void researchlib$forceloadForceloadLimitById(UUID owner, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OpacClaimLimits.forceloadLimit(owner, cir.getReturnValueI()));
    }

    @Inject(method = "getPlayerFullForceloadLimit(Lnet/minecraft/server/level/ServerPlayer;)I", at = @At("RETURN"), cancellable = true)
    private void researchlib$forceloadForceloadLimitByPlayer(ServerPlayer owner, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OpacClaimLimits.forceloadLimit(owner.getUUID(), cir.getReturnValueI()));
    }
}
