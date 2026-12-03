package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Server-authoritative existence-lock index for {@code research_lib:element} (design doc §14.3),
 * structurally mirroring {@code core.recipe.ResearchRecipeIndex} - see that class's Javadoc for the
 * full rationale behind the gated-set / revealers-map split (§14.2's partial-reveal semantics apply
 * identically here). Items and blocks are tracked as two entirely independent namespaces (an item id
 * and a block id never collide even if textually identical, e.g. a block and its {@code BlockItem}
 * sharing one {@code ResourceLocation}), each with its own gated set, revealers map, and
 * hide-from-JEI set.
 *
 * <p>Rebuilt once per datapack (re)load, from the same {@code OnDatapackSyncEvent} hook that rebuilds
 * {@link com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex} (see {@code ModEventHandler}).</p>
 */
public final class ResearchElementIndex {

    private static volatile Set<ResourceLocation> gatedItems = Set.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> itemRevealers = Map.of();
    private static volatile Set<ResourceLocation> itemsHiddenFromJei = Set.of();

    private static volatile Set<ResourceLocation> gatedBlocks = Set.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> blockRevealers = Map.of();
    private static volatile Set<ResourceLocation> blocksHiddenFromJei = Set.of();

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
        Set<ResourceLocation> nextGatedItems = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextItemRevealers = new HashMap<>();
        Set<ResourceLocation> nextItemsHidden = new HashSet<>();

        Set<ResourceLocation> nextGatedBlocks = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextBlockRevealers = new HashMap<>();
        Set<ResourceLocation> nextBlocksHidden = new HashSet<>();

        // TreeMap for deterministic node iteration order, matching ResearchRecipeIndex (§14.6).
        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            if (!nodeFilter.test(nodeId)) {
                continue;
            }

            for (LockTarget lock : node.locks()) {
                if (lock instanceof ElementLockTarget elementLock) {
                    nextGatedItems.addAll(elementLock.items());
                    nextGatedBlocks.addAll(elementLock.blocks());
                    if (elementLock.hideFromJei()) {
                        nextItemsHidden.addAll(elementLock.items());
                        nextBlocksHidden.addAll(elementLock.blocks());
                    }
                }
            }

            for (LockTarget reveal : node.effectiveReveals()) {
                if (reveal instanceof ElementLockTarget elementLock) {
                    for (ResourceLocation itemId : elementLock.items()) {
                        nextItemRevealers.computeIfAbsent(itemId, id -> new ArrayList<>()).add(nodeId);
                    }
                    for (ResourceLocation blockId : elementLock.blocks()) {
                        nextBlockRevealers.computeIfAbsent(blockId, id -> new ArrayList<>()).add(nodeId);
                    }
                }
            }
        }

        gatedItems = Set.copyOf(nextGatedItems);
        itemRevealers = freeze(nextItemRevealers);
        itemsHiddenFromJei = Set.copyOf(nextItemsHidden);

        gatedBlocks = Set.copyOf(nextGatedBlocks);
        blockRevealers = freeze(nextBlockRevealers);
        blocksHiddenFromJei = Set.copyOf(nextBlocksHidden);
    }

    private static Map<ResourceLocation, List<ResourceLocation>> freeze(Map<ResourceLocation, List<ResourceLocation>> source) {
        Map<ResourceLocation, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : source.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(frozen);
    }

    /** §28.4: every item id gated by at least one node's {@code locks} (lock-status debug tool enumeration). */
    public static Set<ResourceLocation> gatedItemIds() {
        return gatedItems;
    }

    public static boolean isItemGated(ResourceLocation itemId) {
        return gatedItems.contains(itemId);
    }

    public static List<ResourceLocation> itemRevealersFor(ResourceLocation itemId) {
        return itemRevealers.getOrDefault(itemId, List.of());
    }

    public static boolean isItemHiddenFromJei(ResourceLocation itemId) {
        return itemsHiddenFromJei.contains(itemId);
    }

    public static Set<ResourceLocation> itemsHiddenFromJei() {
        return itemsHiddenFromJei;
    }

    /** §28.4: every block id gated by at least one node's {@code locks} (lock-status debug tool enumeration). */
    public static Set<ResourceLocation> gatedBlockIds() {
        return gatedBlocks;
    }

    public static boolean isBlockGated(ResourceLocation blockId) {
        return gatedBlocks.contains(blockId);
    }

    public static List<ResourceLocation> blockRevealersFor(ResourceLocation blockId) {
        return blockRevealers.getOrDefault(blockId, List.of());
    }

    public static boolean isBlockHiddenFromJei(ResourceLocation blockId) {
        return blocksHiddenFromJei.contains(blockId);
    }

    public static Set<ResourceLocation> blocksHiddenFromJei() {
        return blocksHiddenFromJei;
    }

    private ResearchElementIndex() {
    }
}
