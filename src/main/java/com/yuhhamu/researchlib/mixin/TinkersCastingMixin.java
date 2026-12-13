package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.casting.ICastingRecipe;
import slimeknights.tconstruct.library.recipe.molding.MoldingRecipe;
import slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity;

@Mixin(value = CastingBlockEntity.class, remap = false)
public abstract class TinkersCastingMixin {

    @Shadow
    private ICastingRecipe lastCastingRecipe;

    @Shadow
    private MoldingRecipe lastMoldingRecipe;

    @Inject(method = "findCastingRecipe", at = @At("HEAD"))
    private void researchlib$forgetLockedCasting(CallbackInfoReturnable<ICastingRecipe> cir) {
        if (lastCastingRecipe != null && GenericCraftGate.isLocked(lastCastingRecipe)) {
            lastCastingRecipe = null;
        }
    }

    @Inject(method = "findMoldingRecipe", at = @At("HEAD"))
    private void researchlib$forgetLockedMolding(CallbackInfoReturnable<MoldingRecipe> cir) {
        if (lastMoldingRecipe != null && GenericCraftGate.isLocked(lastMoldingRecipe)) {
            lastMoldingRecipe = null;
        }
    }
}
