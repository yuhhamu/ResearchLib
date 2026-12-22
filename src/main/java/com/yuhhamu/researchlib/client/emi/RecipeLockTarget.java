package com.yuhhamu.researchlib.client.emi;

import com.yuhhamu.researchlib.client.ClientBrewingLockView;
import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** What one EMI recipe is keyed by on the research side: a recipe id, or brewing combinations. */
interface RecipeLockTarget {

    boolean isLocked();

    /** The node to send the player to, or {@code null} if none is known. */
    ResourceLocation blockingNode();

    default String blockingNodeTitle() {
        ResourceLocation nodeId = blockingNode();
        if (nodeId == null) {
            return null;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(nodeId);
        return node == null ? null : node.title();
    }

    /** {@code null} when research can never lock {@code recipe}. */
    static RecipeLockTarget of(EmiRecipe recipe) {
        if (recipe.getCategory() == VanillaEmiRecipeCategories.BREWING) {
            return Brewing.of(recipe);
        }
        ResourceLocation id = recipe.getId();
        if (id != null && ClientRecipeLockView.isGated(id)) {
            return new ById(id);
        }
        Recipe<?> backing = recipe.getBackingRecipe();
        if (backing != null && ClientRecipeLockView.isGated(backing.getId())) {
            return new ById(backing.getId());
        }
        return null;
    }

    record ById(ResourceLocation recipeId) implements RecipeLockTarget {

        @Override
        public boolean isLocked() {
            return ClientRecipeLockView.isLocked(recipeId);
        }

        @Override
        public ResourceLocation blockingNode() {
            ResourceLocation nodeId = ClientRecipeLockView.blockingNodeFor(recipeId);
            return nodeId != null ? nodeId : ClientResearchTreeData.nodeForRecipe(recipeId);
        }
    }

    /** EMI brewing recipes list their inputs as (base potion, ingredient). */
    record Brewing(List<ResourceLocation> ingredients, List<Optional<ResourceLocation>> basePotions,
                   Optional<ResourceLocation> resultPotion) implements RecipeLockTarget {

        static Brewing of(EmiRecipe recipe) {
            List<EmiIngredient> inputs = recipe.getInputs();
            if (inputs.size() < 2) {
                return null;
            }
            Set<Optional<ResourceLocation>> bases = new LinkedHashSet<>();
            for (EmiStack stack : inputs.get(0).getEmiStacks()) {
                potionOf(stack.getItemStack()).ifPresent(id -> bases.add(Optional.of(id)));
            }
            Set<ResourceLocation> ingredients = new LinkedHashSet<>();
            for (EmiStack stack : inputs.get(1).getEmiStacks()) {
                ItemStack item = stack.getItemStack();
                if (!item.isEmpty()) {
                    ResourceLocation id = ForgeRegistries.ITEMS.getKey(item.getItem());
                    if (id != null) {
                        ingredients.add(id);
                    }
                }
            }
            if (ingredients.isEmpty()) {
                return null;
            }
            Optional<ResourceLocation> result = recipe.getOutputs().isEmpty()
                    ? Optional.empty() : potionOf(recipe.getOutputs().get(0).getItemStack());
            return new Brewing(List.copyOf(ingredients),
                    bases.isEmpty() ? List.of(Optional.empty()) : List.copyOf(bases), result);
        }

        private static Optional<ResourceLocation> potionOf(ItemStack stack) {
            if (stack.isEmpty()) {
                return Optional.empty();
            }
            return Optional.ofNullable(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(stack)));
        }

        @Override
        public boolean isLocked() {
            for (ResourceLocation ingredient : ingredients) {
                for (Optional<ResourceLocation> base : basePotions) {
                    if (ClientBrewingLockView.isLocked(ingredient, base, resultPotion)) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public ResourceLocation blockingNode() {
            for (ResourceLocation ingredient : ingredients) {
                for (Optional<ResourceLocation> base : basePotions) {
                    if (ClientBrewingLockView.isLocked(ingredient, base, resultPotion)) {
                        ResourceLocation nodeId = ClientBrewingLockView.blockingNodeFor(ingredient, base, resultPotion);
                        if (nodeId != null) {
                            return nodeId;
                        }
                    }
                }
            }
            return null;
        }
    }
}
