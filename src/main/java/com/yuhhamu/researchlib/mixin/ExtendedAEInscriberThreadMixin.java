package com.yuhhamu.researchlib.mixin;

import appeng.api.networking.ticking.TickRateModulation;
import appeng.blockentity.grid.AENetworkPowerBlockEntity;
import appeng.recipes.handlers.InscriberRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import com.yuhhamu.researchlib.core.compat.extendedae.ExtendedAEHosts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Extended Inscriber runs its own threads; same rule and wake-up handling as the AE2 Inscriber. */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.me.InscriberThread", remap = false)
public abstract class ExtendedAEInscriberThreadMixin {

    @Unique
    private boolean researchlib$blocked;

    @Inject(method = "getTask", at = @At("RETURN"), cancellable = true)
    private void researchlib$gateTask(CallbackInfoReturnable<InscriberRecipe> cir) {
        InscriberRecipe task = cir.getReturnValue();
        researchlib$blocked = task != null
                && ExtendedAEHosts.hostOf(this) instanceof AENetworkPowerBlockEntity host
                && AE2Machines.isLocked(host, task.getId());
        if (researchlib$blocked) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"), cancellable = true)
    private void researchlib$stayAwake(CallbackInfoReturnable<TickRateModulation> cir) {
        if (researchlib$blocked && cir.getReturnValue() == TickRateModulation.SLEEP) {
            cir.setReturnValue(TickRateModulation.IDLE);
        }
    }

    @Inject(method = "isSleep", at = @At("RETURN"), cancellable = true)
    private void researchlib$startAwake(CallbackInfoReturnable<Boolean> cir) {
        if (researchlib$blocked) {
            cir.setReturnValue(false);
        }
    }
}
