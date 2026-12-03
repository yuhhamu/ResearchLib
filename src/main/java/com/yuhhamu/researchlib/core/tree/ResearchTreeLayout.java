package com.yuhhamu.researchlib.core.tree;

import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.ResolvedResearchGraph;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Self-implemented "Factorio-style vertical tree" layout (design doc §25.2, 2026-08-16 - replaces
 * the previous Sugiyama-style horizontal layered layout described at §6.6; the decision was to
 * replace outright rather than keep both layouts alongside a mode-switcher UI, per §25.6/the user's
 * firm "ツリーは縦方向" requirement).
 *
 * <p>Each node's {@code prerequisites[0]} - the first entry of the already soft-dependency-filtered,
 * order-preserving {@link ResolvedResearchGraph#prerequisitesOf} list - is treated as that node's
 * sole "primary parent" in a pseudo-tree; {@code prerequisites[1..]} ("confluence" prerequisites,
 * §25.2.1 point 5) never affect layout position, only the primary-parent chain does:
 *
 * <ol>
 *   <li>{@code depth(node) = depth(primaryParent) + 1} - a node with no primary parent (no
 *       prerequisites at all, or whose {@code prerequisites[0]} falls outside this node's own
 *       category - see below) is a root of its category's pseudo-tree, depth 0</li>
 *   <li>subtree width, bottom-up: a leaf's width is 1; an internal node's width is the sum of its
 *       (primary-parent) children's widths</li>
 *   <li>X position, top-down: a node's children are laid out left-to-right, each occupying its own
 *       width, and the parent is centered over its children's combined span</li>
 * </ol>
 *
 * <p>Computed independently per {@code display.category} (unchanged from §6.6 - one cluster per
 * category; a {@code prerequisites[0]} reference to a different category can't be used for *this*
 * category's tree position, so it's treated the same as "no primary parent" - a root - rather than
 * crossing categories), reusing the same "compute once at reload, cache, sync via
 * {@code TreeSyncPacket}" pattern as before (§25.2.2 - only what the cached coordinates mean
 * changed, not when/how they're computed).
 *
 * <p><b>§27.2 (2026-08-17, tree-tab removal / unified multi-tree canvas):</b> {@link #compute}
 * now lays every category's independently-computed cluster out side by side on one shared canvas
 * (previously each category's positions started back at row 0, meaningful only within its own tab) -
 * see {@link #compute}'s Javadoc for the offset math. {@link Position#row} is therefore no longer
 * "centered within this category alone" but "centered within this category's horizontal slot on the
 * shared canvas".</p>
 *
 * <p><b>§27 (2026-08-17, click-filter compact re-layout, §25.6 "案B"):</b> the core per-node-set
 * algorithm (steps 1-4 above) is factored out into {@link #computeSubset}, taking the node id
 * collection plus a caller-supplied {@code prerequisitesOf}/{@code sortHintOf} lookup instead of a
 * {@link ResearchNode} map + {@link ResolvedResearchGraph} - this lets the exact same algorithm run
 * server-side (the full per-category layout, via {@link #computeForCategory} below) and client-side
 * (a one-off compact layout of just a click-filtered node subset, {@code ResearchTreeScreen}) without
 * duplicating the tree-building/width/position math. A client-side subset call always produces a
 * fresh, self-contained coordinate space starting at row/column 0 - it is never merged into the
 * shared multi-cluster canvas {@link #compute} builds.</p>
 *
 * <p>{@link Position#column} holds the generation/depth and {@link Position#row} holds the centered
 * horizontal position - the field that used to map directly to screen-X now maps to screen-Y,
 * matching §25.2.2's "列(column)=X から 列=Y" framing; {@code
 * com.yuhhamu.researchlib.client.ResearchTreeScreen} does the corresponding axis swap when turning
 * these into pixel coordinates.
 */
public final class ResearchTreeLayout {

    /**
     * §27.2: horizontal gap (in the same integer "leaf-slot" units as {@link Position#row}, i.e.
     * one slot per leaf column) left between adjacent category clusters on the shared canvas.
     */
    private static final int CLUSTER_MARGIN = 2;

    public record Position(int column, int row) {
    }

    /**
     * Computes layout positions for all non-excluded nodes. Each {@code display.category} is laid
     * out independently as its own vertical-tree cluster ({@link #computeForCategory}), then the
     * clusters are placed side by side on one shared canvas (§27.2, 2026-08-17 tree-tab removal):
     * categories are visited in sorted-id order for a stable, deterministic cluster order across
     * reloads, each cluster's {@code row} values are shifted so the cluster's own minimum row becomes
     * 0, then offset by a running cursor (previous clusters' width + {@link #CLUSTER_MARGIN}) so no
     * two clusters overlap horizontally. {@code column} (depth/generation, the screen-Y axis) is left
     * untouched - every cluster's tree grows downward from its own row 0 independently, exactly as
     * before §27.2, only now sharing one canvas instead of one per tab.
     *
     * <p>Nodes {@link ResolvedResearchGraph#isExcluded(ResourceLocation) excluded} from the graph
     * (§13.8, prerequisite cycles) are skipped entirely - they failed to load.</p>
     */
    public static Map<ResourceLocation, Position> compute(Map<ResourceLocation, ResearchNode> nodes, ResolvedResearchGraph graph) {
        // TreeMap (ResourceLocation's natural/string ordering): deterministic cluster left-to-right
        // order across reloads, independent of HashMap iteration order.
        Map<ResourceLocation, List<ResourceLocation>> byCategory = new TreeMap<>();
        for (var entry : nodes.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (graph.isExcluded(id)) {
                continue;
            }
            byCategory.computeIfAbsent(entry.getValue().display().category(), k -> new ArrayList<>()).add(id);
        }

        Map<ResourceLocation, Position> result = new HashMap<>();
        int rowCursor = 0;
        for (List<ResourceLocation> categoryNodes : byCategory.values()) {
            Map<ResourceLocation, Position> local = computeForCategory(categoryNodes, nodes, graph);
            if (local.isEmpty()) {
                continue;
            }
            int minRow = local.values().stream().mapToInt(Position::row).min().orElse(0);
            int maxRow = local.values().stream().mapToInt(Position::row).max().orElse(0);
            for (var e : local.entrySet()) {
                Position p = e.getValue();
                result.put(e.getKey(), new Position(p.column(), p.row() - minRow + rowCursor));
            }
            rowCursor += (maxRow - minRow + 1) + CLUSTER_MARGIN;
        }
        // §82 (2026-12-03): hand-placed nodes. A node that carries `position` is moved to exactly that
        // slot on the shared canvas after every cluster has been laid out, so an override never shifts
        // another cluster or another node (its auto-laid children stay where the algorithm put them).
        // Overrides are absolute canvas coordinates, i.e. x = row, y = column.
        for (var entry : nodes.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (!result.containsKey(id)) {
                continue;
            }
            entry.getValue().position().ifPresent(pos -> result.put(id, new Position(pos.y(), pos.x())));
        }
        return result;
    }

    private static Map<ResourceLocation, Position> computeForCategory(List<ResourceLocation> ids, Map<ResourceLocation, ResearchNode> nodes,
                                                                        ResolvedResearchGraph graph) {
        return computeSubset(ids, graph::prerequisitesOf, id -> nodes.get(id).display().sortHint());
    }

    /**
     * §27 (§25.6 "案B"): the reusable core of the vertical-tree algorithm (§25.2.1 steps 1-4),
     * generalized over any node id collection plus caller-supplied lookups rather than a
     * {@link ResearchNode} map / {@link ResolvedResearchGraph} - lets both the server-side
     * per-category full layout ({@link #computeForCategory}) and a client-side one-off compact
     * layout of an arbitrary node subset (e.g. {@code ResearchTreeScreen}'s click-filter view, using
     * {@code TreeSyncPacket.NodeEntry#prerequisites()}/{@code #sortHint()} as the lookups) share one
     * implementation. {@code prerequisitesOf} should return the same order-preserving, already
     * soft-dependency-resolved list {@link ResolvedResearchGraph#prerequisitesOf} would (index 0 =
     * primary parent, §25.2.1); a primary parent outside {@code ids} is treated as "no primary
     * parent" (this subset's root), exactly like a cross-category reference is in the server-side
     * per-category case.
     *
     * <p>Always returns a fresh, self-contained coordinate space: the returned positions' rows are
     * never offset to coexist with any other subset's - that clustering step is {@link #compute}'s
     * job alone, and is meaningless for a one-off client-side subset layout.</p>
     */
    public static Map<ResourceLocation, Position> computeSubset(Collection<ResourceLocation> ids,
                                                                  Function<ResourceLocation, List<ResourceLocation>> prerequisitesOf,
                                                                  ToIntFunction<ResourceLocation> sortHintOf) {
        Set<ResourceLocation> idSet = new HashSet<>(ids);
        Comparator<ResourceLocation> order = Comparator
                .comparingInt(sortHintOf)
                .thenComparing(ResourceLocation::toString);

        // §25.2.1 step 1: primary parent = prerequisites[0], only when it belongs to this same
        // node set (see class javadoc).
        Map<ResourceLocation, ResourceLocation> primaryParent = new HashMap<>();
        Map<ResourceLocation, List<ResourceLocation>> children = new HashMap<>();
        List<ResourceLocation> roots = new ArrayList<>();
        for (ResourceLocation id : ids) {
            List<ResourceLocation> prereqs = prerequisitesOf.apply(id);
            ResourceLocation parent = (prereqs == null || prereqs.isEmpty()) ? null : prereqs.get(0);
            if (parent != null && idSet.contains(parent)) {
                primaryParent.put(id, parent);
            } else {
                primaryParent.put(id, null);
                roots.add(id);
            }
        }
        for (ResourceLocation id : ids) {
            ResourceLocation parent = primaryParent.get(id);
            if (parent != null) {
                children.computeIfAbsent(parent, k -> new ArrayList<>()).add(id);
            }
        }
        roots.sort(order);
        for (List<ResourceLocation> kids : children.values()) {
            kids.sort(order);
        }

        // §25.2.1 step 2: depth via the primary-parent chain, BFS from every root. The primary-parent
        // edges are a subset of the caller's already-acyclic effective prerequisite edges (§13.8
        // excludes cycles upstream server-side; a client-side subset is itself a BFS closure over an
        // already-acyclic synced graph), so this can never loop.
        Map<ResourceLocation, Integer> depth = new HashMap<>();
        Deque<ResourceLocation> queue = new ArrayDeque<>();
        for (ResourceLocation root : roots) {
            depth.put(root, 0);
            queue.addLast(root);
        }
        // §81: putIfAbsent にした - primary-parent の輪が万一この BFS から到達できてしまっても
        // 無限ループにならないようにするため(到達不能な輪の救済は下の orphan 処理が担当)。
        while (!queue.isEmpty()) {
            ResourceLocation id = queue.removeFirst();
            int d = depth.get(id);
            for (ResourceLocation child : children.getOrDefault(id, List.of())) {
                if (depth.putIfAbsent(child, d + 1) == null) {
                    queue.addLast(child);
                }
            }
        }

        // §81 (2026-10-31): roots から到達できないノードを追加の root として救済する。
        //
        // primary-parent が同じ ids の中にあるのに roots からは辿り着けない状態 - 例えば
        // prerequisites[0] どうしが輪を作っているクライアント側サブセット - のノードは depth にも
        // centerX にも入らないため、下の Math.round(centerX.get(id)) のアンボックスで NPE に
        // なっていた。computeSubset は ResearchTreeScreen の mouseClicked(クリックフィルタ)から
        // 直接呼ばれるので、これはそのままクライアントのクラッシュを意味する。
        List<ResourceLocation> orphans = new ArrayList<>();
        for (ResourceLocation id : ids) {
            if (!depth.containsKey(id)) {
                orphans.add(id);
            }
        }
        orphans.sort(order);
        for (ResourceLocation orphan : orphans) {
            if (depth.containsKey(orphan)) {
                continue; // 直前の orphan からの BFS で拾われた
            }
            roots.add(orphan);
            depth.put(orphan, 0);
            queue.addLast(orphan);
            while (!queue.isEmpty()) {
                ResourceLocation id = queue.removeFirst();
                int d = depth.get(id);
                for (ResourceLocation child : children.getOrDefault(id, List.of())) {
                    if (depth.putIfAbsent(child, d + 1) == null) {
                        queue.addLast(child);
                    }
                }
            }
        }

        // §25.2.1 step 3: bottom-up subtree width (leaf = 1, internal = sum of children's widths).
        Map<ResourceLocation, Integer> width = new HashMap<>();
        for (ResourceLocation root : roots) {
            computeWidth(root, children, width);
        }

        // §25.2.1 step 4: top-down centered X position; multiple roots (defensive - the design
        // assumes a single root, "foundations", per category/subset) are laid out left-to-right at
        // the very top.
        Map<ResourceLocation, Double> centerX = new HashMap<>();
        double cursor = 0;
        for (ResourceLocation root : roots) {
            assignX(root, cursor, children, width, centerX);
            cursor += width.getOrDefault(root, 1);
        }

        // §81: 最後の防波堤として getOrDefault。上の orphan 救済で全ノードが depth/centerX を
        // 持つはずだが、ここで NPE を出すとゲームが落ちるので既定値に倒す方を選ぶ。
        Map<ResourceLocation, Position> result = new HashMap<>();
        for (ResourceLocation id : ids) {
            int x = (int) Math.round(centerX.getOrDefault(id, 0.0));
            result.put(id, new Position(depth.getOrDefault(id, 0), x));
        }
        return result;
    }

    /**
     * §81 (2026-10-31): 再帰 → 明示スタックによる反復実装。深い primary-parent チェーン
     * (数千ノードの一本道)で {@code StackOverflowError} になっていた。{@code StackOverflowError}
     * は {@code Error} なので一般的な {@code catch (Exception)} では拾えず、GUI 描画中なら
     * そのままクライアントが落ちる。
     *
     * <p>pre-order で辿って逆順に畳む: pre-order では親が必ず全子孫より先に現れるので、その逆順は
     * 「子が親より先」= 正しい bottom-up 順になる。{@code visited} セットは primary-parent が
     * 輪を作っているデータでも無限ループしないための防御(§81 修正項目11の指示どおり)。</p>
     */
    private static int computeWidth(ResourceLocation root, Map<ResourceLocation, List<ResourceLocation>> children,
                                     Map<ResourceLocation, Integer> width) {
        Deque<ResourceLocation> stack = new ArrayDeque<>();
        List<ResourceLocation> preOrder = new ArrayList<>();
        Set<ResourceLocation> visited = new HashSet<>();
        stack.addLast(root);
        while (!stack.isEmpty()) {
            ResourceLocation id = stack.removeLast();
            if (!visited.add(id)) {
                continue;
            }
            preOrder.add(id);
            for (ResourceLocation kid : children.getOrDefault(id, List.of())) {
                stack.addLast(kid);
            }
        }
        for (int i = preOrder.size() - 1; i >= 0; i--) {
            ResourceLocation id = preOrder.get(i);
            List<ResourceLocation> kids = children.getOrDefault(id, List.of());
            if (kids.isEmpty()) {
                width.put(id, 1);
                continue;
            }
            int total = 0;
            for (ResourceLocation kid : kids) {
                total += width.getOrDefault(kid, 1);
            }
            width.put(id, total);
        }
        return width.getOrDefault(root, 1);
    }

    /** One pending {@link #assignX} placement: a node plus the left edge of the span it owns (§81). */
    private record LayoutTask(ResourceLocation id, double leftEdge) {
    }

    /**
     * §81 (2026-10-31): 再帰 → 明示スタック({@link #computeWidth} と同じ理由)。各タスクが自分の
     * {@code leftEdge} を持ち歩くので、スタックの取り出し順が再帰版と違っても結果の座標は同一。
     * {@code visited} は輪に対する防御。
     */
    private static void assignX(ResourceLocation root, double leftEdge, Map<ResourceLocation, List<ResourceLocation>> children,
                                 Map<ResourceLocation, Integer> width, Map<ResourceLocation, Double> centerX) {
        Deque<LayoutTask> stack = new ArrayDeque<>();
        Set<ResourceLocation> visited = new HashSet<>();
        stack.addLast(new LayoutTask(root, leftEdge));
        while (!stack.isEmpty()) {
            LayoutTask task = stack.removeLast();
            if (!visited.add(task.id())) {
                continue;
            }
            double w = width.getOrDefault(task.id(), 1);
            centerX.put(task.id(), task.leftEdge() + w / 2.0);
            double childLeft = task.leftEdge();
            for (ResourceLocation kid : children.getOrDefault(task.id(), List.of())) {
                stack.addLast(new LayoutTask(kid, childLeft));
                childLeft += width.getOrDefault(kid, 1);
            }
        }
    }

    private ResearchTreeLayout() {
    }
}
