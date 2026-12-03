package com.yuhhamu.researchlib.mixin;

import appeng.blockentity.misc.ChargerBlockEntity;
import appeng.blockentity.misc.ChargerRecipes;
import appeng.recipes.handlers.ChargerRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** §98 (2026-12-04): the Charger does not process a recipe that is locked for the placer's research. */
@Mixin(value = ChargerBlockEntity.class, remap = false)
public abstract class AE2ChargerMixin {

    @Redirect(method = "doWork", at = @At(value = "INVOKE",
            target = "Lappeng/blockentity/misc/ChargerRecipes;findRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lappeng/recipes/handlers/ChargerRecipe;"))
    private ChargerRecipe researchlib$gateRecipe(Level level, ItemStack input) {
        ChargerRecipe recipe = ChargerRecipes.findRecipe(level, input);
        if (recipe != null && AE2Machines.isLocked((ChargerBlockEntity) (Object) this, recipe.getId())) {
            return null;
        }
        return recipe;
    }
}
