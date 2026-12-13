package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.block.core.tile.FluidExtractorTile;
import com.buuz135.industrial.recipe.FluidExtractorRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FluidExtractorTile.class, remap = false)
public abstract class IFFluidExtractorMixin {

    @Shadow
    private FluidExtractorRecipe currentRecipe;

    @Inject(method = "work", at = @At("HEAD"))
    private void researchlib$forgetLocked(CallbackInfoReturnable<?> cir) {
        if (currentRecipe != null && GenericCraftGate.isLocked(currentRecipe)) {
            currentRecipe = null;
        }
    }
}
