package com.yuhhamu.researchlib.core.data;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Builds a {@link ResolvedResearchGraph} from the raw loaded node/currency maps - the "graph
 * construction pass" described in the design doc (§13.2/§13.6/§13.8/§13.10). Runs once per
 * datapack reload generation:
 *
 * <ol>
 *   <li>§13.8 cycle detection (DFS over the raw prerequisite graph; any node on a detected back
 *       edge's cycle chain is excluded from the graph entirely as a load failure, ERROR-logged).
 *       <b>§81 (2026-10-31)</b>: the exclusion is now <b>propagated transitively</b> to every node
 *       that depends on an excluded one - see {@link #propagateExclusions}</li>
 *   <li>§13.2/§13.6 soft-dependency resolution (a prerequisite/cost reference to a node/currency
 *       that does not exist is dropped rather than left dangling; the referencing node simply
 *       treats that entry as already satisfied. WARN-logged)</li>
 *   <li>§13.10 display icon fallback ({@code display.icon} not resolving to a registered item or
 *       block falls back to {@code minecraft:barrier}, WARN-logged)</li>
 *   <li>ツリーパック依存関係検証 (added 2026-08-15): 各ノードの{@code prerequisites}/{@code cost}が
 *       別の{@code research_tree}に所属する要素(別ツリーのノード、または{@code tree}を宣言した通貨)を
 *       参照している場合、参照元ノードの所属ツリーの{@code research_tree}定義の{@code dependencies}に
 *       参照先ツリーIDが含まれているかを確認する。含まれていなければWARN-logged(ロード自体は失敗させない)</li>
 * </ol>
 *
 * Processing order is the node ID's sorted ({@link ResourceLocation#compareTo}) string form
 * throughout, so repeated reloads of the same data always report/exclude the same things (§13.8:
 * "処理順序はresearch_nodeのID の昇順で固定し...非決定的な挙動を避ける").
 */
final class ResearchGraphResolver {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation FALLBACK_ICON = new ResourceLocation("minecraft", "barrier");

    private enum Color {WHITE, GRAY, BLACK}

    static ResolvedResearchGraph resolve(Map<ResourceLocation, ResearchNode> nodes, Map<ResourceLocation, ResearchCurrency> currencies,
                                          Map<ResourceLocation, ResearchTree> trees) {
        List<ResourceLocation> sortedIds = new ArrayList<>(nodes.keySet());
        Collections.sort(sortedIds);

        Set<ResourceLocation> cyclic = new TreeSet<>();
        Map<ResourceLocation, Color> color = new HashMap<>();
        for (ResourceLocation id : sortedIds) {
            if (color.getOrDefault(id, Color.WHITE) == Color.WHITE) {
                detectCycles(id, nodes, color, cyclic);
            }
        }
        // §81: 循環に巻き込まれたノードに依存する下流ノードも除外する(propagateExclusions の Javadoc)。
        Set<ResourceLocation> excluded = propagateExclusions(sortedIds, nodes, cyclic);

        Map<ResourceLocation, List<ResourceLocation>> effectivePrereqs = new HashMap<>();
        Map<ResourceLocation, List<ResearchNode.CostEntry>> effectiveCost = new HashMap<>();
        Map<ResourceLocation, ResourceLocation> effectiveIcon = new HashMap<>();

        for (ResourceLocation id : sortedIds) {
            if (excluded.contains(id)) {
                // excluded entirely - treated as a load failure, same bucket as a structurally
                // broken node (§13.1 table row for "ノード自体が構造的に壊れている場合")
                continue;
            }
            ResearchNode node = nodes.get(id);

            List<ResourceLocation> filteredPrereqs = new ArrayList<>();
            for (ResourceLocation prereq : node.prerequisites()) {
                if (!nodes.containsKey(prereq)) {
                    LOGGER.warn("research_lib: node {} has a prerequisite {} that does not exist; treating it as already satisfied", id, prereq);
                    continue;
                }
                if (excluded.contains(prereq)) {
                    // §81: ここに来るのは propagateExclusions の取りこぼし(= バグ)だけ。到達しても
                    // 「満たした」扱いにはせず ERROR で残す(WARN から昇格: 以前はこの経路で
                    // 下流の枝が丸ごと無料解禁されていた)。
                    LOGGER.error("research_lib: node {} has a prerequisite {} that was excluded from the graph; the referencing node should have been excluded too - treating the prerequisite as UNSATISFIED", id, prereq);
                    filteredPrereqs.add(prereq);
                    continue;
                }
                filteredPrereqs.add(prereq);
            }
            effectivePrereqs.put(id, List.copyOf(filteredPrereqs));

            List<ResearchNode.CostEntry> filteredCost = new ArrayList<>();
            for (ResearchNode.CostEntry entry : node.cost()) {
                if (!currencies.containsKey(entry.currency())) {
                    LOGGER.warn("research_lib: node {} has a cost entry referencing currency {} that does not exist; treating that entry as already satisfied", id, entry.currency());
                    continue;
                }
                filteredCost.add(entry);
            }
            effectiveCost.put(id, List.copyOf(filteredCost));

            ResourceLocation icon = node.display().icon();
            if (!isRegisteredItemOrBlock(icon)) {
                LOGGER.warn("research_lib: node {} display icon {} does not resolve to a registered item or block; falling back to {}", id, icon, FALLBACK_ICON);
                effectiveIcon.put(id, FALLBACK_ICON);
            }
        }

        validateTreeDependencies(sortedIds, nodes, currencies, trees, excluded);

        return new ResolvedResearchGraph(Map.copyOf(effectivePrereqs), Map.copyOf(effectiveCost), Map.copyOf(effectiveIcon), Set.copyOf(excluded));
    }

    /**
     * ツリーパック依存関係検証 (added 2026-08-15)。各ノードについて、{@code prerequisites}が指す別
     * ノードの所属ツリー({@code display.category})と、{@code cost}が指す{@code research_currency}の
     * {@code tree}を調べ、それが参照元ノードの所属ツリーと異なる場合は、参照元ツリーの
     * {@code research_tree}定義の{@code dependencies}にその参照先ツリーIDが宣言されているかを確認する。
     * 宣言されていなければWARN-logged。{@code research_lib:recipe}等ノード/通貨以外を指すロック
     * ターゲットはこの検証の対象外(ノード間参照とcurrency参照のみが対象)。
     */
    private static void validateTreeDependencies(List<ResourceLocation> sortedIds, Map<ResourceLocation, ResearchNode> nodes,
                                                   Map<ResourceLocation, ResearchCurrency> currencies, Map<ResourceLocation, ResearchTree> trees,
                                                   Set<ResourceLocation> cyclic) {
        for (ResourceLocation id : sortedIds) {
            if (cyclic.contains(id)) {
                continue;
            }
            ResearchNode node = nodes.get(id);
            ResourceLocation sourceTree = node.display().category();

            for (ResourceLocation prereq : node.prerequisites()) {
                ResearchNode prereqNode = nodes.get(prereq);
                if (prereqNode == null || cyclic.contains(prereq)) {
                    continue; // already reported as a dangling/cyclic reference above
                }
                checkCrossTreeReference(id, sourceTree, prereqNode.display().category(), prereq, trees);
            }

            for (ResearchNode.CostEntry entry : node.cost()) {
                ResearchCurrency currency = currencies.get(entry.currency());
                if (currency == null) {
                    continue; // already reported as a dangling reference above
                }
                Optional<ResourceLocation> currencyTree = currency.tree();
                if (currencyTree.isEmpty()) {
                    continue; // global currency (no tree declared) - always referenceable
                }
                checkCrossTreeReference(id, sourceTree, currencyTree.get(), entry.currency(), trees);
            }
        }
    }

    private static void checkCrossTreeReference(ResourceLocation nodeId, ResourceLocation sourceTree, ResourceLocation targetTree,
                                                  ResourceLocation referencedId, Map<ResourceLocation, ResearchTree> trees) {
        if (targetTree.equals(sourceTree)) {
            return;
        }
        ResearchTree sourceTreeDef = trees.get(sourceTree);
        List<ResourceLocation> declaredDependencies = sourceTreeDef != null ? sourceTreeDef.dependencies() : List.of();
        if (!declaredDependencies.contains(targetTree)) {
            LOGGER.warn("research_lib: ノード {} がツリー {} の要素 {} を参照していますが、依存関係が宣言されていません"
                    + "(ツリー {} の 'dependencies' に {} を追加してください)", nodeId, targetTree, referencedId, sourceTree, targetTree);
        }
    }

    private static boolean isRegisteredItemOrBlock(ResourceLocation id) {
        return ForgeRegistries.ITEMS.containsKey(id) || ForgeRegistries.BLOCKS.containsKey(id);
    }

    /**
     * §81 (2026-10-31): 循環除外の<b>伝播</b>。
     *
     * <p>§13.8 は循環ノードだけをグラフから除外していたが、「除外されたノードを
     * {@code prerequisites} に持つノード」はその前提を<b>「すでに満たした」扱い</b>(WARNのみ)に
     * していた。結果として、循環1件の巻き添えでその先の枝が全部いきなり研究可能になるという、
     * 「壊れたデータが研究を無料で解禁する」最悪の失敗モードになっていた。ここで除外集合の
     * 推移閉包を取り、巻き込まれた下流ノードもロード失敗として扱う(ERROR)。</p>
     *
     * <p>逆辺(依存元)マップを1度だけ作ってワークリストで回すので、計算量は O(V+E)。
     * 報告順はノードIDの昇順({@link TreeSet})で固定し、再ロードで出力が揺れないようにする
     * (§13.8 の決定性要件と同じ理由)。</p>
     */
    private static Set<ResourceLocation> propagateExclusions(List<ResourceLocation> sortedIds,
                                                               Map<ResourceLocation, ResearchNode> nodes,
                                                               Set<ResourceLocation> cyclic) {
        Map<ResourceLocation, List<ResourceLocation>> dependents = new HashMap<>();
        for (ResourceLocation id : sortedIds) {
            for (ResourceLocation prereq : nodes.get(id).prerequisites()) {
                if (!nodes.containsKey(prereq)) {
                    continue; // soft dependency (§13.2) - never excluded, so never propagates
                }
                dependents.computeIfAbsent(prereq, k -> new ArrayList<>()).add(id);
            }
        }

        Set<ResourceLocation> excluded = new TreeSet<>(cyclic);
        Deque<ResourceLocation> work = new ArrayDeque<>(cyclic);
        Set<ResourceLocation> propagated = new TreeSet<>();
        while (!work.isEmpty()) {
            ResourceLocation id = work.removeFirst();
            for (ResourceLocation dependent : dependents.getOrDefault(id, List.of())) {
                if (excluded.add(dependent)) {
                    propagated.add(dependent);
                    work.addLast(dependent);
                }
            }
        }
        if (!propagated.isEmpty()) {
            LOGGER.error("research_lib: these nodes depend (directly or transitively) on a node excluded for a circular prerequisite reference and are therefore excluded too - without this they would have treated the broken prerequisite as already satisfied and unlocked their whole downstream branch for free: {}", propagated);
        }
        return excluded;
    }

    /** One frame of {@link #detectCycles}'s explicit DFS stack (§81). */
    private static final class Frame {
        private final ResourceLocation id;
        private final List<ResourceLocation> prereqs;
        private int next;

        private Frame(ResourceLocation id, List<ResourceLocation> prereqs) {
            this.id = id;
            this.prereqs = prereqs;
        }
    }

    /**
     * DFS back-edge cycle detection. When a prerequisite is currently GRAY (an ancestor on the
     * active path), the slice of the path from that prerequisite through the current node
     * (inclusive) is the cycle; every node on it is added to {@code cyclic}.
     *
     * <p><b>§81 (2026-10-31): 明示スタックによる反復実装に置き換えた.</b> 以前は再帰で、前提
     * チェーンが深いデータパック(数千ノードの一本道など)で {@code StackOverflowError} を
     * 投げていた。{@code StackOverflowError} は {@code Error} なので一般的な
     * {@code catch (Exception)} では拾えず、リロード処理のどこかで黙って全データが落ちる。
     * 探索順・{@code cyclic} の内容・ログ出力は再帰版と完全に同じ(前提IDの昇順で辿り、
     * {@code path} は挿入順の {@link ArrayList} で保持する)。</p>
     */
    private static void detectCycles(ResourceLocation start, Map<ResourceLocation, ResearchNode> nodes,
                                       Map<ResourceLocation, Color> color, Set<ResourceLocation> cyclic) {
        Deque<Frame> stack = new ArrayDeque<>();
        List<ResourceLocation> path = new ArrayList<>();

        color.put(start, Color.GRAY);
        path.add(start);
        stack.addLast(new Frame(start, sortedPrerequisites(nodes, start)));

        while (!stack.isEmpty()) {
            Frame frame = stack.peekLast();
            if (frame.next >= frame.prereqs.size()) {
                stack.removeLast();
                path.remove(path.size() - 1);
                color.put(frame.id, Color.BLACK);
                continue;
            }
            ResourceLocation prereq = frame.prereqs.get(frame.next++);
            if (!nodes.containsKey(prereq)) {
                continue; // soft dependency (§13.2), not a cycle candidate
            }
            Color prereqColor = color.getOrDefault(prereq, Color.WHITE);
            if (prereqColor == Color.GRAY) {
                List<ResourceLocation> chain = new ArrayList<>();
                boolean collecting = false;
                for (ResourceLocation onPath : path) {
                    if (onPath.equals(prereq)) {
                        collecting = true;
                    }
                    if (collecting) {
                        chain.add(onPath);
                    }
                }
                chain.add(prereq);
                cyclic.addAll(chain);
                LOGGER.error("research_lib: circular prerequisite reference detected - these nodes will fail to load and be excluded from the research graph: {}", chain);
            } else if (prereqColor == Color.WHITE) {
                color.put(prereq, Color.GRAY);
                path.add(prereq);
                stack.addLast(new Frame(prereq, sortedPrerequisites(nodes, prereq)));
            }
        }
    }

    private static List<ResourceLocation> sortedPrerequisites(Map<ResourceLocation, ResearchNode> nodes, ResourceLocation id) {
        List<ResourceLocation> prereqs = new ArrayList<>(nodes.get(id).prerequisites());
        Collections.sort(prereqs);
        return prereqs;
    }

    private ResearchGraphResolver() {
    }
}
