package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.extendedcrafting.ECWrappedRecipeId;

import com.blakebr0.extendedcrafting.tileentity.AutoTableTileEntity;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AutoTableTileEntity.class, remap = false)
public abstract class ECAutoTableMixin {

    @Shadow
    private AutoTableTileEntity.WrappedRecipe recipe;

    @Shadow
    private boolean isGridChanged;

    @Inject(method = "getActiveRecipe", at = @At("HEAD"))
    private void researchlib$forgetLocked(CallbackInfoReturnable<AutoTableTileEntity.WrappedRecipe> cir) {
        if (recipe != null && GenericCraftGate.isLockedNow(((ECWrappedRecipeId) recipe).researchlib$recipeId())) {
            recipe = null;
            isGridChanged = true;
        }
        GenericCraftGate.startWatching();
    }

    @Inject(method = "getActiveRecipe", at = @At("RETURN"))
    private void researchlib$retryLocked(CallbackInfoReturnable<AutoTableTileEntity.WrappedRecipe> cir) {
        if (GenericCraftGate.stopWatching()) {
            isGridChanged = true;
        }
    }
}
