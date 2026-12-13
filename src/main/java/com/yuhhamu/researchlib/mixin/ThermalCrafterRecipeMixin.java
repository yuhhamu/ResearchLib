package com.yuhhamu.researchlib.mixin;

import cofh.thermal.core.util.recipes.machine.CrafterRecipe;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalRecipeIds;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CrafterRecipe.class, remap = false)
public abstract class ThermalCrafterRecipeMixin {

    @Inject(method = "<init>(ILnet/minecraft/world/item/crafting/Recipe;Lnet/minecraft/core/RegistryAccess;)V", at = @At("RETURN"))
    private void researchlib$bind(int energy, Recipe<?> recipe, RegistryAccess registryAccess, CallbackInfo ci) {
        ThermalRecipeIds.bind(this, recipe.getId());
    }
}
