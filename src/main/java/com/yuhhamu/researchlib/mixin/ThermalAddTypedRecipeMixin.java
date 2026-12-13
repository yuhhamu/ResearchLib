package com.yuhhamu.researchlib.mixin;

import cofh.thermal.core.util.managers.machine.SmelterRecipeManager;
import cofh.thermal.lib.util.managers.SingleItemRecipeManager;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import cofh.thermal.lib.util.recipes.internal.BaseMachineRecipe;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalRecipeIds;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalSourceRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {SingleItemRecipeManager.class, SmelterRecipeManager.class}, remap = false)
public abstract class ThermalAddTypedRecipeMixin {

    @Inject(method = "addRecipe(Lcofh/thermal/lib/util/recipes/ThermalRecipe;Lcofh/thermal/lib/util/recipes/internal/BaseMachineRecipe$RecipeType;)V",
            at = @At("HEAD"))
    private void researchlib$begin(ThermalRecipe recipe, BaseMachineRecipe.RecipeType type, CallbackInfo ci) {
        ThermalRecipeIds.begin(recipe instanceof ThermalSourceRecipe source && source.researchlib$sourceId() != null
                ? source.researchlib$sourceId() : recipe.getId());
    }

    @Inject(method = "addRecipe(Lcofh/thermal/lib/util/recipes/ThermalRecipe;Lcofh/thermal/lib/util/recipes/internal/BaseMachineRecipe$RecipeType;)V",
            at = @At("RETURN"))
    private void researchlib$end(ThermalRecipe recipe, BaseMachineRecipe.RecipeType type, CallbackInfo ci) {
        ThermalRecipeIds.end();
    }
}
