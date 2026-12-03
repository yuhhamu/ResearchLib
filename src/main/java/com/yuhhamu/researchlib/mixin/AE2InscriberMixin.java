package com.yuhhamu.researchlib.mixin;

import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.recipes.handlers.InscriberRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * §98 (2026-12-04): the Inscriber has no task while its recipe is locked for its owner's research.
 * AE2 puts an Inscriber without work to sleep and only wakes it when its inventory changes, so
 * while a recipe is held back it keeps ticking slowly instead - finishing the research then starts
 * the press by itself.
 */
@Mixin(value = InscriberBlockEntity.class, remap = false)
public abstract class AE2InscriberMixin {

    @Unique
    private boolean researchlib$blocked;

    @Inject(method = "getTask", at = @At("RETURN"), cancellable = true)
    private void researchlib$gateTask(CallbackInfoReturnable<InscriberRecipe> cir) {
        InscriberRecipe task = cir.getReturnValue();
        researchlib$blocked = task != null && AE2Machines.isLocked((InscriberBlockEntity) (Object) this, task.getId());
        if (researchlib$blocked) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "tickingRequest", at = @At("RETURN"), cancellable = true)
    private void researchlib$stayAwake(IGridNode node, int ticksSinceLastCall, CallbackInfoReturnable<TickRateModulation> cir) {
        if (researchlib$blocked && cir.getReturnValue() == TickRateModulation.SLEEP) {
            cir.setReturnValue(TickRateModulation.IDLE);
        }
    }

    @Inject(method = "getTickingRequest", at = @At("RETURN"), cancellable = true)
    private void researchlib$startAwake(IGridNode node, CallbackInfoReturnable<TickingRequest> cir) {
        TickingRequest request = cir.getReturnValue();
        if (researchlib$blocked && request.isSleeping()) {
            cir.setReturnValue(new TickingRequest(request.minTickRate(), request.maxTickRate(), false, request.canBeAlerted()));
        }
    }
}
