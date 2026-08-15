package com.yuuhamu.researchlib.core.tree;

import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.data.ResolvedResearchGraph;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Self-implemented Sugiyama-style layered layout (design doc §6.6, implementation choice recorded
 * in §6.6/decision 2026-08-14): longest-path column assignment, then a barycenter heuristic for
 * row assignment within each column, computed independently per {@code display.category}.
 *
 * <p>Reads prerequisites exclusively through the supplied {@link ResolvedResearchGraph} (§13.2/
 * §13.6/§13.8) rather than the raw {@link ResearchNode#prerequisites()} - soft-dependency filtering
 * and cycle exclusion are handled once, centrally, by the graph construction pass; this class no
 * longer duplicates that filtering itself (previously had its own ad-hoc
 * {@code nodes.containsKey(prereq)} check and its own separate cycle guard, exactly the kind of
 * "same filter written twice" inconsistency the design doc calls out avoiding, §13.6).
 */
public final class ResearchTreeLayout {

    public record Position(int column, int row) {
    }

    /**
     * Computes layout positions for all non-excluded nodes, grouped and computed independently per
     * category. Nodes {@link ResolvedResearchGraph#isExcluded(ResourceLocation) excluded} from the
     * graph (§13.8, prerequisite cycles) are skipped entirely - they failed to load.
     */
    public static Map<ResourceLocation, Position> compute(Map<ResourceLocation, ResearchNode> nodes, ResolvedResearchGraph graph) {
        Map<ResourceLocation, List<ResourceLocation>> byCategory = new HashMap<>();
        for (var entry : nodes.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (graph.isExcluded(id)) {
                continue;
            }
            byCategory.computeIfAbsent(entry.getValue().display().category(), k -> new ArrayList<>()).add(id);
        }

        Map<ResourceLocation, Position> result = new HashMap<>();
        for (List<ResourceLocation> categoryNodes : byCategory.values()) {
            result.putAll(computeForCategory(categoryNodes, nodes, graph));
        }
        return result;
    }

    private static Map<ResourceLocation, Position> computeForCategory(List<ResourceLocation> ids, Map<ResourceLocation, ResearchNode> nodes,
                                                                        ResolvedResearchGraph graph) {
        Map<ResourceLocation, Integer> column = new HashMap<>();
        for (ResourceLocation id : ids) {
            resolveColumn(id, graph, column, new HashSet<>());
        }

        Map<Integer, List<ResourceLocation>> byColumn = new TreeMap<>();
        for (ResourceLocation id : ids) {
            byColumn.computeIfAbsent(column.get(id), k -> new ArrayList<>()).add(id);
        }

        for (List<ResourceLocation> colNodes : byColumn.values()) {
            colNodes.sort(Comparator
                    .comparingInt((ResourceLocation id) -> nodes.get(id).display().sortHint())
                    .thenComparing(ResourceLocation::toString));
        }

        Map<ResourceLocation, Integer> row = new HashMap<>();
        for (List<ResourceLocation> colNodes : byColumn.values()) {
            for (int i = 0; i < colNodes.size(); i++) {
                row.put(colNodes.get(i), i);
            }
        }

        List<Integer> columnKeys = new ArrayList<>(byColumn.keySet());
        for (int pass = 0; pass < 4; pass++) {
            for (Integer col : columnKeys) {
                List<ResourceLocation> colNodes = byColumn.get(col);
                Map<ResourceLocation, Double> barycenter = new HashMap<>();
                for (ResourceLocation id : colNodes) {
                    List<Integer> neighbourRows = new ArrayList<>();
                    for (ResourceLocation prereq : graph.prerequisitesOf(id)) {
                        Integer r = row.get(prereq);
                        if (r != null) {
                            neighbourRows.add(r);
                        }
                    }
                    for (ResourceLocation otherId : ids) {
                        if (graph.prerequisitesOf(otherId).contains(id)) {
                            Integer r = row.get(otherId);
                            if (r != null) {
                                neighbourRows.add(r);
                            }
                        }
                    }
                    double avg = neighbourRows.isEmpty()
                            ? row.get(id)
                            : neighbourRows.stream().mapToInt(Integer::intValue).average().orElse(row.get(id));
                    barycenter.put(id, avg);
                }
                colNodes.sort(Comparator
                        .comparingDouble((ResourceLocation id) -> barycenter.get(id))
                        .thenComparingInt(id -> nodes.get(id).display().sortHint())
                        .thenComparing(ResourceLocation::toString));
                for (int i = 0; i < colNodes.size(); i++) {
                    row.put(colNodes.get(i), i);
                }
            }
        }

        Map<ResourceLocation, Position> result = new HashMap<>();
        for (ResourceLocation id : ids) {
            result.put(id, new Position(column.get(id), row.get(id)));
        }
        return result;
    }

    private static int resolveColumn(ResourceLocation id, ResolvedResearchGraph graph,
                                      Map<ResourceLocation, Integer> memo, Set<ResourceLocation> inProgress) {
        Integer cached = memo.get(id);
        if (cached != null) {
            return cached;
        }
        if (!inProgress.add(id)) {
            // Defensive only: the graph construction pass (§13.8) already excludes any node that
            // participates in a prerequisite cycle, so effectivePrerequisites is a DAG by
            // construction and this branch should be unreachable in practice.
            memo.put(id, 0);
            return 0;
        }
        int col = 0;
        for (ResourceLocation prereq : graph.prerequisitesOf(id)) {
            col = Math.max(col, resolveColumn(prereq, graph, memo, inProgress) + 1);
        }
        inProgress.remove(id);
        memo.put(id, col);
        return col;
    }

    private ResearchTreeLayout() {
    }
}
