package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.CraftingGridGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The cooking table looks its recipe up in Cooking for Blockheads' own list, so neither the result
 * slot nor {@code RecipeManagerMixin} sees it. Same lookup, but a recipe the crafting player has
 * not researched is passed over (the crafting-table rule, {@link CraftingGridGate}).
 */
@Pseudo
@Mixin(targets = "net.blay09.mods.cookingforblockheads.registry.CookingRegistry", remap = false)
public abstract class CfbCookingRegistryMixin {

    @Shadow(remap = false)
    @Final
    private static List<Recipe<Container>> recipeList;

    @Inject(method = "findFoodRecipe", at = @At("HEAD"), cancellable = true)
    private static void researchlib$findUnlocked(@Coerce TransientCraftingContainer craftBook, Level level,
                                                 RecipeType<?> type, Item item,
                                                 CallbackInfoReturnable<Recipe<?>> cir) {
        ServerPlayer player = GenericCraftGate.actingPlayer();
        if (player == null) {
            return;
        }
        for (Recipe<Container> recipe : recipeList) {
            if (recipe.getType() == type && recipe.matches(craftBook, level)
                    && recipe.getResultItem(level.registryAccess()).getItem() == item
                    && CraftingGridGate.allows(player, recipe)) {
                cir.setReturnValue(recipe);
                return;
            }
        }
        cir.setReturnValue(null);
    }
}
