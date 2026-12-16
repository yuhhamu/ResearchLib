package com.yuhhamu.researchlib.core.recipe;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.lock.LockTarget;
import com.yuhhamu.researchlib.core.lock.RecipeLockTarget;
import com.yuhhamu.researchlib.core.lock.RecipeTypeLockTarget;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Server-authoritative recipe-lock index (design doc §12.2, rewritten §14.6 for the {@code
 * locks}/{@code reveals} + {@code research_lib:recipe} {@link LockTarget} model), built by scanning
 * every loaded {@link ResearchNode}'s {@code locks} (declares gating) and {@code
 * ResearchNode#effectiveReveals()} (declares actual grant) for {@link RecipeLockTarget} entries. A
 * recipe never declared in any node's {@code locks} is not tracked here at all, which is by design:
 * only recipes explicitly wired into the research tree are considered "gated" (§12.1) - everything
 * else remains fully craftable, matching the opt-in nature of the whole unlock system.
 *
 * <p>Because §14.2 allows the same recipe to be declared in more than one node's {@code locks}
 * while only some of those nodes actually {@code reveals} it, a single {@code recipeId -> nodeId}
 * map is no longer sufficient to answer "is this unlocked for this scope" - that question is now OR
 * over every <em>revealer</em> node (see {@link #revealersFor}). A single representative node is
 * still tracked separately ({@link #recipeToRepresentativeNode}, deterministically the
 * lowest-sorted node id that locks the recipe) purely for the JEI "研究へ" navigation link and
 * {@code TreeSyncPacket} (§12.2), which only need one place to point to, not the full unlock
 * semantics.</p>
 *
 * <p>Rebuilt once per datapack (re)load, from the same {@code OnDatapackSyncEvent} hook that
 * triggers {@code TreeSyncPacket} broadcasts (see {@code ModEventHandler}), so it is always in sync
 * with what gets sent to clients.</p>
 */
public final class ResearchRecipeIndex {

    private static volatile Set<ResourceLocation> gatedRecipes = Set.of();
    private static volatile Map<ResourceLocation, ResourceLocation> recipeToRepresentativeNode = Map.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> recipeToRevealers = Map.of();
    /** §89: recipe type -> its recipe ids, for every type some {@link RecipeTypeLockTarget} names. */
    private static volatile Map<ResourceLocation, List<ResourceLocation>> recipesByLockedType = Map.of();
    private static volatile Set<RecipeType<?>> gatedTypes = Set.of();

    /**
     * §52 (2026-09-08): {@code nodeFilter} (normally "does this node's tree count as enabled for
     * this world", see {@link LockIndices#rebuildAll}) excludes nodes of disabled research trees
     * from the index entirely. Design doc §13.4 defines a disabled tree's nodes as "resolved as if
     * they did not exist"; before this change their {@code locks} still gated content that no
     * enabled node could ever reveal (e.g. a debug-tree-only world would have had every
     * {@code vanilla_progress} recipe permanently locked once the §52 codec fix made those locks
     * actually load).
     */
    public static void rebuild(java.util.function.Predicate<ResourceLocation> nodeFilter, RecipeManager recipeManager) {
        // §89: research_lib:recipe_type locks name whole RecipeTypes; expand each to its recipe ids
        // once here (sorted, so the representative node / reveal order is deterministic).
        Set<ResourceLocation> wantedTypes = new HashSet<>();
        for (ResearchNode node : ResearchDataManager.nodes().values()) {
            for (LockTarget lock : node.locks()) {
                if (lock instanceof RecipeTypeLockTarget typeLock) {
                    wantedTypes.addAll(typeLock.recipeTypes());
                }
            }
            for (LockTarget reveal : node.effectiveReveals()) {
                if (reveal instanceof RecipeTypeLockTarget typeLock) {
                    wantedTypes.addAll(typeLock.recipeTypes());
                }
            }
        }
        Map<ResourceLocation, List<ResourceLocation>> byType = new HashMap<>();
        if (!wantedTypes.isEmpty() && recipeManager != null) {
            for (Recipe<?> recipe : recipeManager.getRecipes()) {
                ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (typeId != null && wantedTypes.contains(typeId)) {
                    byType.computeIfAbsent(typeId, k -> new ArrayList<>()).add(recipe.getId());
                }
            }
        }
        Map<ResourceLocation, List<ResourceLocation>> frozenByType = new HashMap<>();
        for (ResourceLocation typeId : wantedTypes) {
            List<ResourceLocation> ids = new ArrayList<>(byType.getOrDefault(typeId, List.of()));
            ids.sort(java.util.Comparator.comparing(ResourceLocation::toString));
            frozenByType.put(typeId, List.copyOf(ids));
        }
        recipesByLockedType = Map.copyOf(frozenByType);

        Set<ResourceLocation> nextGated = new HashSet<>();
        Map<ResourceLocation, ResourceLocation> nextRepresentative = new HashMap<>();
        Map<ResourceLocation, List<ResourceLocation>> nextRevealers = new HashMap<>();

        // TreeMap: deterministic ascending-id iteration, so "first locker" (representative node)
        // never depends on HashMap iteration order (§14.6 - the old implementation's collision
        // behavior was explicitly non-deterministic, this fixes that as a side effect of the rewrite).
        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            if (!nodeFilter.test(nodeId)) {
                continue;
            }

            for (LockTarget lock : node.locks()) {
                if (lock instanceof RecipeLockTarget recipeLock) {
                    for (ResourceLocation recipeId : recipeLock.recipes()) {
                        nextGated.add(recipeId);
                        nextRepresentative.putIfAbsent(recipeId, nodeId);
                    }
                } else if (lock instanceof RecipeTypeLockTarget typeLock) {
                    for (ResourceLocation recipeId : recipesOf(typeLock)) {
                        nextGated.add(recipeId);
                        nextRepresentative.putIfAbsent(recipeId, nodeId);
                    }
                }
            }

            for (LockTarget reveal : node.effectiveReveals()) {
                if (reveal instanceof RecipeLockTarget recipeLock) {
                    for (ResourceLocation recipeId : recipeLock.recipes()) {
                        nextRevealers.computeIfAbsent(recipeId, id -> new ArrayList<>()).add(nodeId);
                    }
                } else if (reveal instanceof RecipeTypeLockTarget typeLock) {
                    for (ResourceLocation recipeId : recipesOf(typeLock)) {
                        nextRevealers.computeIfAbsent(recipeId, id -> new ArrayList<>()).add(nodeId);
                    }
                }
            }
        }

        if (recipeManager != null && !nextGated.isEmpty() && DerivedRecipes.any()) {
            for (Recipe<?> recipe : recipeManager.getRecipes()) {
                ResourceLocation source = DerivedRecipes.sourceOf(recipe.getId());
                if (source == null || !nextGated.contains(source)) {
                    continue;
                }
                nextGated.add(recipe.getId());
                ResourceLocation node = nextRepresentative.get(source);
                if (node != null) {
                    nextRepresentative.putIfAbsent(recipe.getId(), node);
                }
                List<ResourceLocation> revealers = nextRevealers.get(source);
                if (revealers != null) {
                    nextRevealers.put(recipe.getId(), new ArrayList<>(revealers));
                }
            }
        }

        Set<RecipeType<?>> nextGatedTypes = new HashSet<>();
        if (recipeManager != null && !nextGated.isEmpty()) {
            for (Recipe<?> recipe : recipeManager.getRecipes()) {
                if (nextGated.contains(recipe.getId())) {
                    nextGatedTypes.add(recipe.getType());
                }
            }
        }
        gatedRecipes = Set.copyOf(nextGated);
        gatedTypes = Set.copyOf(nextGatedTypes);
        recipeToRepresentativeNode = Map.copyOf(nextRepresentative);
        Map<ResourceLocation, List<ResourceLocation>> frozenRevealers = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : nextRevealers.entrySet()) {
            frozenRevealers.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        recipeToRevealers = Map.copyOf(frozenRevealers);
        RecipeLockEpoch.bump();
    }

    /** §89: the recipe ids of {@code typeId} as of the last rebuild (empty for a type no lock names). */
    public static List<ResourceLocation> recipesOfType(ResourceLocation typeId) {
        return recipesByLockedType.getOrDefault(typeId, List.of());
    }

    private static List<ResourceLocation> recipesOf(RecipeTypeLockTarget typeLock) {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation typeId : typeLock.recipeTypes()) {
            out.addAll(recipesOfType(typeId));
        }
        return out;
    }

    /** The representative research node for {@code recipeId} (§12.1/§12.2, JEI navigation only - see class doc). */
    public static Optional<ResourceLocation> nodeForRecipe(ResourceLocation recipeId) {
        return Optional.ofNullable(recipeToRepresentativeNode.get(recipeId));
    }

    public static boolean hasGatedRecipes(RecipeType<?> type) {
        return gatedTypes.contains(type);
    }

    /** Whether any research node's {@code locks} gates this recipe at all (false = always craftable, not tracked). */
    public static boolean isGated(ResourceLocation recipeId) {
        return gatedRecipes.contains(recipeId);
    }

    /** Every node id whose {@code effectiveReveals()} actually grants {@code recipeId} (§14.2 - may be empty even if gated). */
    public static List<ResourceLocation> revealersFor(ResourceLocation recipeId) {
        return recipeToRevealers.getOrDefault(recipeId, List.of());
    }

    /** Every recipe id gated by at least one node's {@code locks} (§14.6, for baseline/re-sync loops like {@code VanillaRecipeLockSync}). */
    public static Set<ResourceLocation> gatedRecipeIds() {
        return gatedRecipes;
    }

    /** Representative {@code recipeId -> nodeId} map (§12.2 - JEI navigation/{@code TreeSyncPacket} only, see class doc). */
    public static Map<ResourceLocation, ResourceLocation> asMap() {
        return recipeToRepresentativeNode;
    }

    /**
     * The first gated recipe (§12.2/§14.6, i.e. one declared in some node's {@code locks}) whose
     * {@link Recipe#getResultItem} matches {@code item}, if any (design doc §12.8 Phase 3, AE2 ME
     * crafting terminal/pattern terminal job gating). {@code recipeManager}/{@code registryAccess}
     * are passed in rather than resolved internally so callers reuse whichever {@code ServerLevel}
     * they already have (mirrors {@link ResearchLockedRecipeSupport#isRecipeUnlocked}'s own
     * caller-supplies-the-level shape). Untracked recipes are never considered (§12.1's "only
     * recipes wired into the research tree are gated" principle) - an item with no gated recipe at
     * all yields an empty result, meaning "always allowed" to every caller of this method.
     */
    public static Optional<ResourceLocation> findGatedRecipeForResultItem(RecipeManager recipeManager, RegistryAccess registryAccess, Item item) {
        for (ResourceLocation recipeId : gatedRecipes) {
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
