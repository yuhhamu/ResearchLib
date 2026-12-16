package com.yuhhamu.researchlib.mixin;

import com.enderio.machines.common.blockentity.task.host.MachineTaskHost;
import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MachineTaskHost.class, remap = false)
public abstract class EnderIOTaskHostMixin {

    @Unique
    private int researchlib$epoch = RecipeLockEpoch.get();

    @Shadow
    public abstract void newTaskAvailable();

    @Inject(method = "tick", at = @At("HEAD"))
    private void researchlib$retryOnLockChange(CallbackInfo ci) {
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch != now) {
            researchlib$epoch = now;
            newTaskAvailable();
        }
    }
}
