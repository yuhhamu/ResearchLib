package com.yuhhamu.researchlib.mixin;

import appeng.blockentity.grid.AENetworkPowerBlockEntity;
import appeng.blockentity.misc.ChargerRecipes;
import appeng.recipes.handlers.ChargerRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The Extended Charger, same rule as the AE2 Charger. */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.tileentities.TileExCharger", remap = false)
public abstract class ExtendedAEChargerMixin {

    @Redirect(method = "doWork", at = @At(value = "INVOKE",
            target = "Lappeng/blockentity/misc/ChargerRecipes;findRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lappeng/recipes/handlers/ChargerRecipe;"))
    private ChargerRecipe researchlib$gateRecipe(Level level, ItemStack input) {
        ChargerRecipe recipe = ChargerRecipes.findRecipe(level, input);
        if (recipe != null && (Object) this instanceof AENetworkPowerBlockEntity machine
                && AE2Machines.isLocked(machine, recipe.getId())) {
            return null;
        }
        return recipe;
    }
}
