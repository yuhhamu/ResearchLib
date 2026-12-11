package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.EnumMap;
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

    private static volatile Map<ItemLockKind, Set<ResourceLocation>> gatedItemsByKind = Map.of();
    private static volatile Map<ItemLockKind, Map<ResourceLocation, List<ResourceLocation>>> itemRevealersByKind = Map.of();
    private static volatile Set<ResourceLocation> gatedItems = Set.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> itemRevealers = Map.of();
    private static volatile Set<ResourceLocation> itemsHiddenFromJei = Set.of();

    private static volatile Map<BlockLockKind, Set<ResourceLocation>> gatedBlocksByKind = Map.of();
    private static volatile Map<BlockLockKind, Map<ResourceLocation, List<ResourceLocation>>> blockRevealersByKind = Map.of();
    private static volatile Set<ResourceLocation> gatedBlocks = Set.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> blockRevealers = Map.of();
    private static volatile Set<ResourceLocation> blocksHiddenFromJei = Set.of();

    public static void rebuild(java.util.function.Predicate<ResourceLocation> nodeFilter) {
        Map<ItemLockKind, Set<ResourceLocation>> nextGatedItemsByKind = new EnumMap<>(ItemLockKind.class);
        Map<ItemLockKind, Map<ResourceLocation, List<ResourceLocation>>> nextItemRevealersByKind = new EnumMap<>(ItemLockKind.class);
        Set<ResourceLocation> nextGatedItems = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextItemRevealers = new HashMap<>();
        Set<ResourceLocation> nextItemsHidden = new HashSet<>();

        Map<BlockLockKind, Set<ResourceLocation>> nextGatedBlocksByKind = new EnumMap<>(BlockLockKind.class);
        Map<BlockLockKind, Map<ResourceLocation, List<ResourceLocation>>> nextBlockRevealersByKind = new EnumMap<>(BlockLockKind.class);
        Set<ResourceLocation> nextGatedBlocks = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextBlockRevealers = new HashMap<>();
        Set<ResourceLocation> nextBlocksHidden = new HashSet<>();

        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            if (!nodeFilter.test(nodeId)) {
                continue;
            }

            for (LockTarget lock : node.locks()) {
                if (lock instanceof ElementLockTarget elementLock) {
                    for (ItemLockKind kind : ItemLockKind.values()) {
                        List<ResourceLocation> ids = elementLock.items(kind);
                        nextGatedItemsByKind.computeIfAbsent(kind, k -> new HashSet<>()).addAll(ids);
                        nextGatedItems.addAll(ids);
                    }
                    for (BlockLockKind kind : BlockLockKind.values()) {
                        List<ResourceLocation> ids = elementLock.blocks(kind);
                        nextGatedBlocksByKind.computeIfAbsent(kind, k -> new HashSet<>()).addAll(ids);
                        nextGatedBlocks.addAll(ids);
                    }
                    if (elementLock.hideFromJei()) {
                        nextItemsHidden.addAll(elementLock.items());
                        nextBlocksHidden.addAll(elementLock.blocks());
                    }
                }
            }

            for (LockTarget reveal : node.effectiveReveals()) {
                if (reveal instanceof ElementLockTarget elementLock) {
                    for (ItemLockKind kind : ItemLockKind.values()) {
                        for (ResourceLocation itemId : elementLock.items(kind)) {
                            addRevealer(nextItemRevealersByKind.computeIfAbsent(kind, k -> new HashMap<>()), itemId, nodeId);
                            addRevealer(nextItemRevealers, itemId, nodeId);
                        }
                    }
                    for (BlockLockKind kind : BlockLockKind.values()) {
                        for (ResourceLocation blockId : elementLock.blocks(kind)) {
                            addRevealer(nextBlockRevealersByKind.computeIfAbsent(kind, k -> new HashMap<>()), blockId, nodeId);
                            addRevealer(nextBlockRevealers, blockId, nodeId);
                        }
                    }
                }
            }
        }

        gatedItemsByKind = freezeSets(nextGatedItemsByKind);
        itemRevealersByKind = freezeByKind(nextItemRevealersByKind);
        gatedItems = Set.copyOf(nextGatedItems);
        itemRevealers = freeze(nextItemRevealers);
        itemsHiddenFromJei = Set.copyOf(nextItemsHidden);

        gatedBlocksByKind = freezeSets(nextGatedBlocksByKind);
        blockRevealersByKind = freezeByKind(nextBlockRevealersByKind);
        gatedBlocks = Set.copyOf(nextGatedBlocks);
        blockRevealers = freeze(nextBlockRevealers);
        blocksHiddenFromJei = Set.copyOf(nextBlocksHidden);
    }

    private static void addRevealer(Map<ResourceLocation, List<ResourceLocation>> map, ResourceLocation id, ResourceLocation nodeId) {
        List<ResourceLocation> list = map.computeIfAbsent(id, key -> new ArrayList<>());
        if (!list.contains(nodeId)) {
            list.add(nodeId);
        }
    }

    private static <K> Map<K, Set<ResourceLocation>> freezeSets(Map<K, Set<ResourceLocation>> source) {
        Map<K, Set<ResourceLocation>> frozen = new HashMap<>();
        source.forEach((kind, ids) -> frozen.put(kind, Set.copyOf(ids)));
        return Map.copyOf(frozen);
    }

    private static <K> Map<K, Map<ResourceLocation, List<ResourceLocation>>> freezeByKind(Map<K, Map<ResourceLocation, List<ResourceLocation>>> source) {
        Map<K, Map<ResourceLocation, List<ResourceLocation>>> frozen = new HashMap<>();
        source.forEach((kind, map) -> frozen.put(kind, freeze(map)));
        return Map.copyOf(frozen);
    }

    private static Map<ResourceLocation, List<ResourceLocation>> freeze(Map<ResourceLocation, List<ResourceLocation>> source) {
        Map<ResourceLocation, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : source.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(frozen);
    }

    public static Set<ResourceLocation> gatedItemIds() {
        return gatedItems;
    }

    public static boolean isItemGated(ResourceLocation itemId) {
        return gatedItems.contains(itemId);
    }

    public static boolean isItemGated(ItemLockKind kind, ResourceLocation itemId) {
        return gatedItemsByKind.getOrDefault(kind, Set.of()).contains(itemId);
    }

    public static List<ResourceLocation> itemRevealersFor(ResourceLocation itemId) {
        return itemRevealers.getOrDefault(itemId, List.of());
    }

    public static List<ResourceLocation> itemRevealersFor(ItemLockKind kind, ResourceLocation itemId) {
        return itemRevealersByKind.getOrDefault(kind, Map.of()).getOrDefault(itemId, List.of());
    }

    public static boolean isItemHiddenFromJei(ResourceLocation itemId) {
        return itemsHiddenFromJei.contains(itemId);
    }

    public static Set<ResourceLocation> itemsHiddenFromJei() {
        return itemsHiddenFromJei;
    }

    public static Set<ResourceLocation> gatedBlockIds() {
        return gatedBlocks;
    }

    public static boolean isBlockGated(ResourceLocation blockId) {
        return gatedBlocks.contains(blockId);
    }

    public static boolean isBlockGated(BlockLockKind kind, ResourceLocation blockId) {
        return gatedBlocksByKind.getOrDefault(kind, Set.of()).contains(blockId);
    }

    public static List<ResourceLocation> blockRevealersFor(ResourceLocation blockId) {
        return blockRevealers.getOrDefault(blockId, List.of());
    }

    public static List<ResourceLocation> blockRevealersFor(BlockLockKind kind, ResourceLocation blockId) {
        return blockRevealersByKind.getOrDefault(kind, Map.of()).getOrDefault(blockId, List.of());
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
