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
 * Server-authoritative action-lock index for {@code research_lib:action} (design doc §14.4/§14.8),
 * structurally identical to {@link ResearchElementIndex} but for a single {@code actionId}
 * namespace rather than items+blocks. Consulted by both {@link ActionLockEventHandler} (Tier1
 * native actions) and {@code core.compat.kubejs.ResearchLibJS#isActionLocked} (Tier2, arbitrary
 * action ids) - the same index answers "is this action id locked for this scope" regardless of
 * which tier is asking.
 */
public final class ResearchActionIndex {

    private static volatile Set<ResourceLocation> gatedActions = Set.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> actionRevealers = Map.of();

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
        Set<ResourceLocation> nextGated = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextRevealers = new HashMap<>();

        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            if (!nodeFilter.test(nodeId)) {
                continue;
            }

            for (var lock : node.locks()) {
                if (lock instanceof ActionLockTarget actionLock) {
                    nextGated.add(actionLock.action());
                }
            }

            for (var reveal : node.effectiveReveals()) {
                if (reveal instanceof ActionLockTarget actionLock) {
                    nextRevealers.computeIfAbsent(actionLock.action(), id -> new ArrayList<>()).add(nodeId);
                }
            }
        }

        gatedActions = Set.copyOf(nextGated);
        Map<ResourceLocation, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : nextRevealers.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        actionRevealers = Map.copyOf(frozen);
    }

    /** §28.4: every action id gated by at least one node's {@code locks} (lock-status debug tool enumeration). */
    public static Set<ResourceLocation> gatedActionIds() {
        return gatedActions;
    }

    public static boolean isActionGated(ResourceLocation actionId) {
        return gatedActions.contains(actionId);
    }

    public static List<ResourceLocation> actionRevealersFor(ResourceLocation actionId) {
        return actionRevealers.getOrDefault(actionId, List.of());
    }

    private ResearchActionIndex() {
    }
}
