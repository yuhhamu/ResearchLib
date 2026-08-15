package com.yuuhamu.researchlib.core.recipe;

import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuuhamu.researchlib.core.unlock.UnlockRecipeEffect;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Server-authoritative reverse index {@code recipeId -> researchNodeId} (design doc §12.2), built
 * by scanning every loaded {@link ResearchNode}'s {@code unlocks} list for
 * {@link UnlockRecipeEffect} entries. A recipe that is never referenced by any
 * {@code research_lib:unlock_recipe} effect is not tracked here at all, which is by design: only
 * recipes explicitly wired into the research tree are considered "gated" (§12.1) — everything else
 * remains fully craftable, matching the opt-in nature of the whole unlock system.
 *
 * <p>Rebuilt once per datapack (re)load, from the same {@code OnDatapackSyncEvent} hook that
 * triggers {@code TreeSyncPacket} broadcasts (see {@code ModEventHandler}), so it is always in sync
 * with what gets sent to clients.</p>
 */
public final class ResearchRecipeIndex {

    private static volatile Map<ResourceLocation, ResourceLocation> recipeToNode = Map.of();

    public static void rebuild() {
        Map<ResourceLocation, ResourceLocation> next = new HashMap<>();
        for (Map.Entry<ResourceLocation, ResearchNode> entry : ResearchDataManager.nodes().entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            for (ResearchUnlockEffect effect : entry.getValue().unlocks()) {
                if (effect instanceof UnlockRecipeEffect unlockRecipeEffect) {
                    for (ResourceLocation recipeId : unlockRecipeEffect.recipes()) {
                        next.put(recipeId, nodeId);
                    }
                }
            }
        }
        recipeToNode = Map.copyOf(next);
    }

    /** The research node whose unlock makes {@code recipeId} craftable, if any (§12.1/§12.2). */
    public static Optional<ResourceLocation> nodeForRecipe(ResourceLocation recipeId) {
        return Optional.ofNullable(recipeToNode.get(recipeId));
    }

    /** Whether any research node gates this recipe at all (false = always craftable, not tracked). */
    public static boolean isGated(ResourceLocation recipeId) {
        return recipeToNode.containsKey(recipeId);
    }

    public static Map<ResourceLocation, ResourceLocation> asMap() {
        return recipeToNode;
    }

    /**
     * The first gated recipe (§12.2, i.e. one referenced by some {@code unlock_recipe} effect) whose
     * {@link Recipe#getResultItem} matches {@code item}, if any (design doc §12.8 Phase 3, AE2 ME
     * crafting terminal/pattern terminal job gating). {@code recipeManager}/{@code registryAccess}
     * are passed in rather than resolved internally so callers reuse whichever {@code ServerLevel}
     * they already have (mirrors {@link ResearchLockedRecipeSupport#isRecipeUnlocked}'s own
     * caller-supplies-the-level shape). Untracked recipes are never considered (§12.1's "only
     * recipes wired into the research tree are gated" principle) - an item with no gated recipe at
     * all yields an empty result, meaning "always allowed" to every caller of this method.
     */
    public static Optional<ResourceLocation> findGatedRecipeForResultItem(RecipeManager recipeManager, RegistryAccess registryAccess, Item item) {
        for (ResourceLocation recipeId : recipeToNode.keySet()) {
            Optional<? extends Recipe<?>> recipe = recipeManager.byKey(recipeId);
            if (recipe.isEmpty()) {
                continue;
            }
            ItemStack result = recipe.get().getResultItem(registryAccess);
            if (!result.isEmpty() && result.is(item)) {
                return Optional.of(recipeId);
            }
        }
        return Optional.empty();
    }

    private ResearchRecipeIndex() {
    }
}
