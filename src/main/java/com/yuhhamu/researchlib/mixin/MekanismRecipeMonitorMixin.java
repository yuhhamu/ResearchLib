package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.common.recipe.lookup.monitor.RecipeCacheLookupMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RecipeCacheLookupMonitor.class, remap = false)
public abstract class MekanismRecipeMonitorMixin<RECIPE extends MekanismRecipe> {

    @Shadow
    protected CachedRecipe<RECIPE> cachedRecipe;

    @Shadow
    protected boolean hasNoRecipe;

    @Inject(method = "updateAndProcess()Z", at = @At("HEAD"))
    private void researchlib$dropLockedRecipe(CallbackInfoReturnable<Boolean> cir) {
        if (cachedRecipe != null && GenericCraftGate.isLocked(cachedRecipe.getRecipe())) {
            cachedRecipe = null;
        }
        GenericCraftGate.startWatching();
    }

    @Inject(method = "updateAndProcess()Z", at = @At("RETURN"))
    private void researchlib$retryWhileLocked(CallbackInfoReturnable<Boolean> cir) {
        if (GenericCraftGate.stopWatching()) {
            hasNoRecipe = false;
        }
    }
}
