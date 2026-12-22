package com.yuhhamu.researchlib.client.emi;

import com.mojang.logging.LogUtils;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;

/**
 * The EMI counterpart of {@code client.jei.ResearchLibJeiRuntime}, with the same method signatures,
 * for opening EMI from the research tree. No EMI type appears in a signature; callers must check that
 * EMI is loaded before calling.
 */
public final class ResearchLibEmiRuntime {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Shows the recipes that produce {@code stack}. */
    public static void openRecipesFor(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        LOGGER.debug("research_lib: opening EMI recipes for {}", stack);
        EmiApi.displayRecipes(EmiStack.of(stack));
    }

    /** Shows the recipes that use {@code stack}. */
    public static void openUsagesFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        LOGGER.debug("research_lib: opening EMI usages for {}", stack);
        EmiApi.displayUses(EmiStack.of(stack));
    }

    /** Shows exactly the recipe {@code recipeId}, or the recipes for {@code fallbackStack} if EMI has none. */
    public static void openRecipe(ResourceLocation recipeId, ItemStack fallbackStack) {
        if (recipeId != null) {
            try {
                EmiRecipe recipe = findRecipe(recipeId);
                if (recipe != null) {
                    LOGGER.debug("research_lib: opening EMI recipe {}", recipeId);
                    EmiApi.displayRecipe(recipe);
                    return;
                }
                LOGGER.debug("research_lib: EMI has no recipe {}, falling back to its result item", recipeId);
            } catch (RuntimeException e) {
                LOGGER.debug("research_lib: could not open EMI on recipe {}, falling back to its result item", recipeId, e);
            }
        }
        openRecipesFor(fallbackStack);
    }

    /** Shows the brewing recipe a brewing lock gates, falling back to its result or its ingredient. */
    public static void openBrewing(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId,
                                   Optional<ResourceLocation> resultPotionId) {
        if (ingredientId == null) {
            return;
        }
        List<EmiRecipe> matches = EmiApi.getRecipeManager().getRecipes(VanillaEmiRecipeCategories.BREWING).stream()
                .filter(recipe -> brewingMatches(recipe, ingredientId, basePotionId, resultPotionId))
                .toList();
        LOGGER.debug("research_lib: {} EMI brewing recipes match ingredient {}", matches.size(), ingredientId);
        if (matches.size() == 1) {
            EmiApi.displayRecipe(matches.get(0));
            return;
        }
        Potion potion = resultPotionId != null && resultPotionId.isPresent()
                ? ForgeRegistries.POTIONS.getValue(resultPotionId.get()) : null;
        if (potion != null) {
            openRecipesFor(PotionUtils.setPotion(new ItemStack(Items.POTION), potion));
            return;
        }
        Item ingredient = ForgeRegistries.ITEMS.getValue(ingredientId);
        if (ingredient != null) {
            openUsagesFor(new ItemStack(ingredient));
        }
    }

    private static boolean brewingMatches(EmiRecipe recipe, ResourceLocation ingredientId,
                                          Optional<ResourceLocation> basePotionId,
                                          Optional<ResourceLocation> resultPotionId) {
        RecipeLockTarget.Brewing brewing = RecipeLockTarget.Brewing.of(recipe);
        if (brewing == null || !brewing.ingredients().contains(ingredientId)) {
            return false;
        }
        if (basePotionId != null && basePotionId.isPresent() && !brewing.basePotions().contains(basePotionId)) {
            return false;
        }
        return resultPotionId == null || resultPotionId.isEmpty() || resultPotionId.equals(brewing.resultPotion());
    }

    private static EmiRecipe findRecipe(ResourceLocation recipeId) {
        EmiRecipe direct = EmiApi.getRecipeManager().getRecipe(recipeId);
        if (direct != null) {
            return direct;
        }
        for (EmiRecipe recipe : EmiApi.getRecipeManager().getRecipes()) {
            Recipe<?> backing = recipe.getBackingRecipe();
            if (backing != null && recipeId.equals(backing.getId())) {
                return recipe;
            }
        }
        return null;
    }

    private ResearchLibEmiRuntime() {
    }
}
