package com.yuhhamu.researchlib.core.data;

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

    /**
     * §81 (2026-10-31): the prerequisite {@link #prerequisitesOf} reports for an
     * {@link #isExcluded excluded} node - an id that is deliberately <b>not</b> a loaded
     * {@code research_node}, so it can never appear in a scope's {@code unlockedNodes()} and
     * therefore can never be satisfied.
     *
     * <p>It also survives the {@code core.tree.ResearchTreeState#isNodeTreeEnabled} escape hatch
     * every prerequisite check pairs with ("a prerequisite in a disabled tree counts as vacuously
     * satisfied", §13.4): that method returns {@code true} for an id that is not a node at all, so
     * the {@code || !isNodeTreeEnabled(...)} half of those checks stays {@code false} too.</p>
     */
    public static final ResourceLocation UNSATISFIABLE_PREREQUISITE =
            new ResourceLocation("research_lib", "excluded_from_research_graph");

    /**
     * §81 (2026-10-31): an excluded node now reports a single {@link #UNSATISFIABLE_PREREQUISITE}
     * instead of an empty list.
     *
     * <p>Previously this was a plain {@code getOrDefault(nodeId, List.of())}, and an excluded node
     * has no entry in {@code effectivePrerequisites} at all - so every caller that did not <em>also</em>
     * check {@link #isExcluded} read a node that failed to load as "a researchable node with no
     * prerequisites at all". Making the unsatisfiable case fall out of this method itself means a
     * caller can no longer get that wrong by omission; the callers that do check
     * {@link #isExcluded} (e.g. {@code NetworkHandler#buildTreeSyncPacket},
     * {@code ResearchTreeLayout#compute}) filter the node out before ever asking, so they are
     * unaffected.</p>
     */
    public List<ResourceLocation> prerequisitesOf(ResourceLocation nodeId) {
        if (isExcluded(nodeId)) {
            return List.of(UNSATISFIABLE_PREREQUISITE);
        }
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
