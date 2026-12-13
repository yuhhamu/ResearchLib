package com.yuhhamu.researchlib.mixin;

import cofh.thermal.lib.util.recipes.internal.BaseMachineRecipe;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalRecipeIds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BaseMachineRecipe.class, remap = false)
public abstract class ThermalMachineRecipeMixin {

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void researchlib$bind(CallbackInfo ci) {
        ThermalRecipeIds.bindCurrent(this);
    }
}
