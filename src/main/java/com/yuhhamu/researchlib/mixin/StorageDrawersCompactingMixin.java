package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.storage.StorageCompactingGate;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.inventory.CraftingContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.util.CompactingHelper", remap = false)
public abstract class StorageDrawersCompactingMixin {

    @Redirect(method = "findAllMatchingRecipes", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/item/crafting/RecipeManager;m_44056_(Lnet/minecraft/world/item/crafting/RecipeType;"
                    + "Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/List;"))
    private List<CraftingRecipe> researchlib$matching(RecipeManager manager, RecipeType<CraftingRecipe> type,
                                                      Container container, Level level) {
        return StorageCompactingGate.unlockedOnly("storagedrawers",
                manager.getRecipesFor(type, (CraftingContainer) container, level));
    }

    @Redirect(method = "findLowerTier", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/item/crafting/RecipeManager;m_44013_(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/List;"))
    private List<CraftingRecipe> researchlib$all(RecipeManager manager, RecipeType<CraftingRecipe> type) {
        return StorageCompactingGate.unlockedOnly("storagedrawers", manager.getAllRecipesFor(type));
    }
}
