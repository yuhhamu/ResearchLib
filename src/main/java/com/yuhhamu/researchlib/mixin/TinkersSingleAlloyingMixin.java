package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.alloying.AlloyRecipe;
import slimeknights.tconstruct.smeltery.block.entity.module.alloying.SingleAlloyingModule;

@Mixin(value = SingleAlloyingModule.class, remap = false)
public abstract class TinkersSingleAlloyingMixin {

    @Shadow
    private AlloyRecipe lastRecipe;

    @Inject(method = "findRecipe", at = @At("HEAD"))
    private void researchlib$forgetLocked(CallbackInfoReturnable<AlloyRecipe> cir) {
        if (lastRecipe != null && GenericCraftGate.isLocked(lastRecipe)) {
            lastRecipe = null;
        }
    }

    @Inject(method = "findRecipe", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<AlloyRecipe> cir) {
        AlloyRecipe recipe = cir.getReturnValue();
        if (recipe != null && GenericCraftGate.isLocked(recipe)) {
            GenericCraftGate.noteHidden();
            lastRecipe = null;
            cir.setReturnValue(null);
        }
    }
}
