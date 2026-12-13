package com.yuhhamu.researchlib.mixin;

import com.hollingsworth.arsnouveau.api.imbuement_chamber.IImbuementRecipe;
import com.hollingsworth.arsnouveau.common.block.tile.ImbuementTile;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ImbuementTile.class, remap = false)
public abstract class ArsImbuementMixin {

    @Shadow
    IImbuementRecipe recipe;

    @Inject(method = "tick", at = @At("HEAD"))
    private void researchlib$forgetLocked(CallbackInfo ci) {
        if (recipe != null && GenericCraftGate.isLockedNow(recipe.getId())) {
            recipe = null;
        }
    }

    @Inject(method = "getRecipeNow", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<IImbuementRecipe> cir) {
        IImbuementRecipe found = cir.getReturnValue();
        if (found != null && GenericCraftGate.isLockedNow(found.getId())) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(null);
        }
    }
}
