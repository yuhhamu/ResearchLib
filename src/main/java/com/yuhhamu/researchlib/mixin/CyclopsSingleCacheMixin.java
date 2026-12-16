package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import org.cyclops.cyclopscore.datastructure.SingleCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SingleCache.class, remap = false)
public abstract class CyclopsSingleCacheMixin {

    @Shadow
    private boolean initialized;

    @Unique
    private int researchlib$epoch;

    @Inject(method = "get", at = @At("HEAD"))
    private void researchlib$expireOnLockChange(Object key, CallbackInfoReturnable<Object> cir) {
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch != now) {
            researchlib$epoch = now;
            initialized = false;
        }
    }
}
