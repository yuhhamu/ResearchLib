package com.yuhhamu.researchlib.mixin;

import cofh.thermal.core.util.managers.machine.BottlerRecipeManager;
import cofh.thermal.core.util.managers.machine.BrewerRecipeManager;
import cofh.thermal.core.util.managers.machine.ChillerRecipeManager;
import cofh.thermal.core.util.managers.machine.CrystallizerRecipeManager;
import cofh.thermal.core.util.managers.machine.PressRecipeManager;
import cofh.thermal.core.util.managers.machine.RefineryRecipeManager;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalRecipeIds;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalSourceRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {PressRecipeManager.class, CrystallizerRecipeManager.class, BrewerRecipeManager.class,
        BottlerRecipeManager.class, RefineryRecipeManager.class, ChillerRecipeManager.class}, remap = false)
public abstract class ThermalAddRecipeMixin {

    @Inject(method = "addRecipe(Lcofh/thermal/lib/util/recipes/ThermalRecipe;)V", at = @At("HEAD"))
    private void researchlib$begin(ThermalRecipe recipe, CallbackInfo ci) {
        ThermalRecipeIds.begin(recipe instanceof ThermalSourceRecipe source && source.researchlib$sourceId() != null
                ? source.researchlib$sourceId() : recipe.getId());
    }

    @Inject(method = "addRecipe(Lcofh/thermal/lib/util/recipes/ThermalRecipe;)V", at = @At("RETURN"))
    private void researchlib$end(ThermalRecipe recipe, CallbackInfo ci) {
        ThermalRecipeIds.end();
    }
}
