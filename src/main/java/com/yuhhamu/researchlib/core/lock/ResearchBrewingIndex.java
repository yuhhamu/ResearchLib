package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Server-authoritative brewing-lock index for {@code research_lib:brewing} (design doc §24.2.1),
 * structurally mirroring {@link ResearchActionIndex} - see that class's Javadoc for the shared
 * gated-set/revealers-map rationale (§14.2's partial-reveal semantics). Keyed by {@link Match} (an
 * {@code ingredient} id plus an optional {@code base_potion} id) rather than a single {@link
 * ResourceLocation}, since a single ingredient item can be gated differently depending on which
 * base potion it is being brewed onto (design doc §24.2.1's OR-across-bottle-slots matching within
 * a single brew attempt, mirrored one level up here as OR-across-revealer-nodes for a given
 * match).
 */
public final class ResearchBrewingIndex {

    /**
     * {@code basePotion} / {@code resultPotion} empty means "any". §98 (2026-12-04): the result
     * potion is part of the key now (it was display-only before), and {@code ingredient} is one
     * concrete item id - a selector lock ({@code #tag}, {@code @mod}, regex) adds one key per item.
     */
    public record Match(ResourceLocation ingredient, Optional<ResourceLocation> basePotion, Optional<ResourceLocation> resultPotion) {
    }

    private static volatile Set<Match> gatedMatches = Set.of();
    private static volatile Map<Match, List<ResourceLocation>> matchRevealers = Map.of();
    /**
     * §81 (2026-10-31): {@link #gatedMatches}の材料ID だけを射影したもの。
     * {@code BrewingStandBlockEntityMixin#isBrewable} のホットループが
     * 「このスロットの材料はそもそもどのノードにもゲートされていないか」を
     * {@code PotionUtils#getPotion}(NBT読み＋レジストリ解決)を1回も呼ばずに判定するため。
     */
    private static volatile Set<ResourceLocation> gatedIngredients = Set.of();

    /**
     * §52 (2026-09-08): {@code nodeFilter} (normally "does this node's tree count as enabled for
     * this world", see {@link LockIndices#rebuildAll}) excludes nodes of disabled research trees
     * from the index entirely. Design doc §13.4 defines a disabled tree's nodes as "resolved as if
     * they did not exist"; before this change their {@code locks} still gated content that no
     * enabled node could ever reveal (e.g. a debug-tree-only world would have had every
     * {@code vanilla_progress} recipe permanently locked once the §52 codec fix made those locks
     * actually load).
     */
    public static void rebuild(java.util.function.Predicate<ResourceLocation> nodeFilter) {
        Set<Match> nextGated = new HashSet<>();
        Map<Match, List<ResourceLocation>> nextRevealers = new HashMap<>();

        // TreeMap for deterministic node iteration order, matching ResearchActionIndex/ResearchElementIndex (§14.6).
        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            if (!nodeFilter.test(nodeId)) {
                continue;
            }

            for (LockTarget lock : node.locks()) {
                if (lock instanceof BrewingLockTarget brewingLock) {
                    nextGated.addAll(matchesOf(brewingLock));
                }
            }

            for (LockTarget reveal : node.effectiveReveals()) {
                if (reveal instanceof BrewingLockTarget brewingLock) {
                    for (Match match : matchesOf(brewingLock)) {
                        nextRevealers.computeIfAbsent(match, id -> new ArrayList<>()).add(nodeId);
                    }
                }
            }
        }

        gatedMatches = Set.copyOf(nextGated);
        // §81: 材料IDだけの射影を同時に作り直す(下の isGatedIngredient 用)。
        Set<ResourceLocation> nextIngredients = new HashSet<>();
        for (Match match : nextGated) {
            nextIngredients.add(match.ingredient());
        }
        gatedIngredients = Set.copyOf(nextIngredients);
        Map<Match, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<Match, List<ResourceLocation>> entry : nextRevealers.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        matchRevealers = Map.copyOf(frozen);
    }

    /** §98: one key per item the lock's ingredient selector stands for. */
    public static List<Match> matchesOf(BrewingLockTarget lock) {
        List<Match> out = new ArrayList<>();
        for (ResourceLocation ingredient : lock.ingredients()) {
            out.add(new Match(ingredient, lock.basePotion(), lock.resultPotion()));
        }
        return out;
    }

    /** §28.4: every gated (ingredient, base_potion) match (lock-status debug tool enumeration). */
    public static Set<Match> gatedMatches() {
        return gatedMatches;
    }

    public static boolean isGated(Match match) {
        return gatedMatches.contains(match);
    }

    /**
     * §81 (2026-10-31): どのノードの {@code research_lib:brewing} ロックも {@code ingredientId} を
     * 材料として宣言していないなら {@code false}。ベースポーションを一切読まずに答えられるので、
     * 毎tick呼ばれる {@code isBrewable} のゲートで「ボトル3本分の {@code PotionUtils#getPotion}」を
     * 回す前のふるい分けに使える。
     */
    public static boolean isGatedIngredient(ResourceLocation ingredientId) {
        return gatedIngredients.contains(ingredientId);
    }

    public static List<ResourceLocation> revealersFor(Match match) {
        return matchRevealers.getOrDefault(match, List.of());
    }

    private ResearchBrewingIndex() {
    }
}
