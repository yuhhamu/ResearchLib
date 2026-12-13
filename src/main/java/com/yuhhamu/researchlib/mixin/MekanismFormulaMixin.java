package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.common.content.assemblicator.RecipeFormula;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RecipeFormula.class, remap = false)
public abstract class MekanismFormulaMixin {

    @Shadow
    public CraftingRecipe recipe;

    @Inject(method = {"isValidFormula()Z", "matches(Lnet/minecraft/world/level/Level;Ljava/util/List;)Z"},
            at = @At("HEAD"), cancellable = true)
    private void researchlib$lockedFormula(CallbackInfoReturnable<Boolean> cir) {
        if (recipe != null && GenericCraftGate.isLocked(recipe)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
