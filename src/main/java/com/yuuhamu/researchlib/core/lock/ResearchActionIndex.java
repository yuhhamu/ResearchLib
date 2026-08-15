package com.yuuhamu.researchlib.core.lock;

import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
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

    public static void rebuild() {
        Set<ResourceLocation> nextGated = new HashSet<>();
        Map<ResourceLocation, List<ResourceLocation>> nextRevealers = new HashMap<>();

        Map<ResourceLocation, ResearchNode> sortedNodes = new TreeMap<>(ResearchDataManager.nodes());

        for (Map.Entry<ResourceLocation, ResearchNode> entry : sortedNodes.entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();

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

    public static boolean isActionGated(ResourceLocation actionId) {
        return gatedActions.contains(actionId);
    }

    public static List<ResourceLocation> actionRevealersFor(ResourceLocation actionId) {
        return actionRevealers.getOrDefault(actionId, List.of());
    }

    private ResearchActionIndex() {
    }
}
