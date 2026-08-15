package com.yuuhamu.researchlib.core.data;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Server-side cache of "effective" (soft-dependency-resolved, cycle-free, icon-fallback-applied)
 * research node data, computed once per datapack reload generation (design doc §13.2/§13.6/§13.8/
 * §13.10). All prerequisite/cost/icon-driven logic (selection eligibility, cost checks, auto-layout
 * column calc, GUI icon rendering) is meant to read from here instead of the raw {@link ResearchNode}
 * fields, so soft-dependency/cycle/icon-fallback handling lives in exactly one place - the design
 * doc's stated goal of avoiding the Researchd-style "children loop filters nulls but parents loop
 * doesn't" inconsistency (§13.6).
 *
 * @param effectivePrerequisites {@code prerequisites} with any reference to a nonexistent node
 *                               removed (design doc §13.2: missing reference = treated as already
 *                               satisfied, not blocking) and any reference to a node excluded for
 *                               being part of a cycle also removed (§13.8)
 * @param effectiveCost          {@code cost} with any entry referencing a nonexistent currency
 *                               removed (§13.2, same "already satisfied" treatment)
 * @param effectiveIcon          only contains an entry for nodes whose {@code display.icon} does
 *                               NOT resolve to a registered item/block - the fallback icon
 *                               ({@code minecraft:barrier}) to use instead (§13.10). Nodes with a
 *                               valid icon are absent from this map; callers should fall back to the
 *                               node's own {@code display.icon} when there is no entry here
 *                               ({@link #iconOf}).
 * @param excludedNodes          node IDs that were part of a detected prerequisite cycle and are
 *                               therefore excluded from the graph entirely, i.e. treated as failed
 *                               to load (§13.8, 2026-08-14 policy change: ERROR + reject rather than
 *                               silently marking as satisfied)
 */
public record ResolvedResearchGraph(
        Map<ResourceLocation, List<ResourceLocation>> effectivePrerequisites,
        Map<ResourceLocation, List<ResearchNode.CostEntry>> effectiveCost,
        Map<ResourceLocation, ResourceLocation> effectiveIcon,
        Set<ResourceLocation> excludedNodes
) {

    public static final ResolvedResearchGraph EMPTY =
            new ResolvedResearchGraph(Map.of(), Map.of(), Map.of(), Set.of());

    public List<ResourceLocation> prerequisitesOf(ResourceLocation nodeId) {
        return effectivePrerequisites.getOrDefault(nodeId, List.of());
    }

    public List<ResearchNode.CostEntry> costOf(ResourceLocation nodeId) {
        return effectiveCost.getOrDefault(nodeId, List.of());
    }

    /** Returns the icon to actually display for {@code nodeId}, applying the §13.10 fallback if needed. */
    public ResourceLocation iconOf(ResourceLocation nodeId, ResourceLocation rawIcon) {
        return effectiveIcon.getOrDefault(nodeId, rawIcon);
    }

    /** True if {@code nodeId} was excluded from the graph entirely (prerequisite cycle, §13.8). */
    public boolean isExcluded(ResourceLocation nodeId) {
        return excludedNodes.contains(nodeId);
    }
}
