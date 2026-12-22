package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.storage.StorageCompactingGate;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Pseudo
@Mixin(targets = "com.buuz135.functionalstorage.util.CompactingUtil", remap = false)
public abstract class FunctionalStorageCompactingMixin {

    @Redirect(method = "findLowerTier", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/item/crafting/RecipeManager;m_44013_(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/List;"))
    private List<CraftingRecipe> researchlib$all(RecipeManager manager, RecipeType<CraftingRecipe> type) {
        return StorageCompactingGate.unlockedOnly("functionalstorage", manager.getAllRecipesFor(type));
    }
}
