package com.yuhhamu.researchlib.core.compat.storage;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class StorageCompactingGate {

    public static <R extends Recipe<?>> List<R> unlockedOnly(String namespace, List<R> recipes) {
        List<R> out = new ArrayList<>(recipes.size());
        for (R recipe : recipes) {
            if (!GenericCraftGate.isLockedByAnyActor(namespace, recipe.getId())) {
                out.add(recipe);
            }
        }
        return out;
    }

    /** Whether a locked crafting recipe makes {@code item} out of one of the other items of the same chain. */
    public static boolean tierLocked(String namespace, ItemStack item, Collection<ItemStack> chain) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (item.isEmpty() || server == null || !server.isSameThread()
                || !ResearchRecipeIndex.hasGatedRecipes(RecipeType.CRAFTING)) {
            return false;
        }
        for (ResourceLocation id : ResearchRecipeIndex.gatedRecipeIds()) {
            Recipe<?> recipe = server.getRecipeManager().byKey(id).orElse(null);
            if (recipe instanceof CraftingRecipe
                    && recipe.getResultItem(server.registryAccess()).is(item.getItem())
                    && madeFromOne(recipe, item, chain)
                    && GenericCraftGate.isLockedByAnyActor(namespace, id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean madeFromOne(Recipe<?> recipe, ItemStack result, Collection<ItemStack> chain) {
        List<Ingredient> ingredients = recipe.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
        if (ingredients.isEmpty()) {
            return false;
        }
        for (ItemStack source : chain) {
            if (!source.isEmpty() && !source.is(result.getItem())
                    && ingredients.stream().allMatch(i -> i.test(source))) {
                return true;
            }
        }
        return false;
    }

    private StorageCompactingGate() {
    }
}
