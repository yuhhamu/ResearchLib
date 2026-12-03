package com.yuhhamu.researchlib.core.data;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Save-time validation for the in-game research tree editor (design doc, "研究ツリーをゲーム内で
 * 作成できるツール" - the tool originally scoped at the old §26 and reinstated after the §28
 * lock-status-tool detour). Reuses {@link ResearchGraphResolver}'s existing prerequisite-cycle
 * detection (package-private, hence this validator lives in {@code core.data} too) rather than
 * introducing a second cycle-detection implementation.
 *
 * <p>Deliberately stricter than the runtime "soft dependency" policy ({@link ResearchGraphResolver}
 * itself only WARN-logs a dangling prerequisite/cost reference and treats it as already satisfied,
 * §13.2): for an authoring tool, a reference to a node/currency/tree id that does not exist is far
 * more likely a typo than an intentional soft-dependency, so this validator treats it as a hard
 * error that blocks the save entirely instead.</p>
 *
 * <p><b>§81 (2026-10-31, レビュー「既存データに dangling 参照が1つでもあると保存が一切通らない」):</b>
 * その厳格検査の対象は「今回の保存で書き換えるノード（{@code editedIds}）」だけに限定する。
 * ランタイムは dangling prerequisite/cost を WARN で許容する（§13.2）ので、jar同椁・他パック側に
 * そういうノードが普通に存在しうる。以前はそれをすべてエラーにしていたため、ユーザーが触っていない
 * ノードの問題で保存が永久に中断し、GUIからの解消手段がなかった。既存ノード起因の問題は
 * {@link Result#warnings()} に回すだけにし、循環も「今回の保存で新たに壊れたもの」（保存前の
 * {@code baseNodes} では除外されていなかったノードが除外された場合）だけをエラーにする。</p>
 */
public final class ResearchNodeEditorValidator {

    /** §81: {@code cost.amount} の上限。GUIは9桁入力だが細工パケットなら {@code Long.MAX_VALUE} も通るため、
     * 後段の累計計算がオーバーフローしない範囲にサーバー側でも落とす。 */
    private static final long MAX_COST_AMOUNT = 1_000_000_000L;
    /** §81: {@code display.sort_hint} の範囲。並び順のヒントなのでこの幅で十分。 */
    private static final int MAX_SORT_HINT = 1_000_000;
    /** §81: タイトル/説明文の文字数上限（GUIの EditBox は 1024 制限）。 */
    private static final int MAX_TEXT_LENGTH = 1024;

    public record Result(boolean success, List<String> errors, List<String> warnings) {
        public static Result ok() {
            return new Result(true, List.of(), List.of());
        }

        /** §81: 警告を添えて返せるようになったファクトリ（エラーが空なら success）。 */
        public static Result of(List<String> errors, List<String> warnings) {
            return new Result(errors.isEmpty(), List.copyOf(errors), List.copyOf(warnings));
        }
    }

    /**
     * §81: id の path/namespace に {@code ..} や空セグメントがないか。{@link ResourceLocation} の文字集合は
     * path 側で {@code /} と {@code .}、namespace 側で {@code .} を許すため、{@code research_lib:../../../../ops}
     * のような id がそのまま通ってしまう（保存先パスの組み立てに使われる = パストラバーサル）。
     * 書き込み先自体の検証は {@code SaveEditorDataPacket} 側でも行うが、エラーメッセージが
     * 分かりやすいようここでも弾く。
     */
    public static String unsafeIdReason(ResourceLocation id) {
        String namespaceProblem = unsafeSegments(id.getNamespace(), false);
        if (namespaceProblem != null) {
            return "namespace '" + id.getNamespace() + "' " + namespaceProblem;
        }
        String pathProblem = unsafeSegments(id.getPath(), true);
        if (pathProblem != null) {
            return "path '" + id.getPath() + "' " + pathProblem;
        }
        return null;
    }

    private static String unsafeSegments(String value, boolean allowSlash) {
        if (value.isEmpty()) {
            return "must not be empty";
        }
        if (!allowSlash && value.indexOf('/') >= 0) {
            return "must not contain '/'";
        }
        if (value.startsWith("/") || value.endsWith("/")) {
            return "must not start or end with '/'";
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isEmpty()) {
                return "must not contain an empty path segment";
            }
            if (segment.equals(".") || segment.equals("..")) {
                return "must not contain a '.' or '..' path segment";
            }
        }
        return null;
    }

    /**
     * @param mergedNodes the full node map the save would produce: currently-loaded nodes with the
     *                     pending upserts applied on top and the pending deletes removed
     * @param baseNodes    the node map as currently loaded, i.e. before this save - only used to tell
     *                     a prerequisite cycle this save introduces (error) from one that was already
     *                     there (warning), §81
     * @param editedIds    the ids this save actually writes (the upserts) - the only ones held to the
     *                     strict authoring rules, §81
     */
    public static Result validate(Map<ResourceLocation, ResearchNode> mergedNodes,
                                   Map<ResourceLocation, ResearchNode> baseNodes,
                                   Set<ResourceLocation> editedIds,
                                   Map<ResourceLocation, ResearchCurrency> currencies,
                                   Map<ResourceLocation, ResearchTree> trees) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (Map.Entry<ResourceLocation, ResearchNode> entry : mergedNodes.entrySet()) {
            ResourceLocation id = entry.getKey();
            ResearchNode node = entry.getValue();
            // §81: 自分が書くノードだけをエラー扱いする。それ以外は警告に回して保存を止めない。
            List<String> sink = editedIds.contains(id) ? errors : warnings;

            for (ResourceLocation prereq : node.prerequisites()) {
                if (!mergedNodes.containsKey(prereq)) {
                    sink.add(id + ": prerequisite " + prereq + " does not exist");
                }
            }
            for (ResearchNode.CostEntry cost : node.cost()) {
                if (!currencies.containsKey(cost.currency())) {
                    sink.add(id + ": cost currency " + cost.currency() + " does not exist");
                }
            }
            if (!trees.containsKey(node.display().category())) {
                sink.add(id + ": category (research_tree) " + node.display().category() + " does not exist");
            }
            if (editedIds.contains(id)) {
                // §81: レンジ検証は「これから書くノード」だけ。GUIの入力制限をすり抜けた細工パケットを止める。
                validateRanges(id, node, errors, warnings);
            }
        }

        // §81: 循環は「この保存で新たに発生したもの」だけをエラーにする。既存データに元から循環がある場合、
        // 以前はそれを理由にいかなる保存も通らなかった。
        Set<ResourceLocation> excludedAfter = excludedIds(mergedNodes, currencies, trees);
        if (!excludedAfter.isEmpty()) {
            Set<ResourceLocation> excludedBefore = excludedIds(baseNodes, currencies, trees);
            Set<ResourceLocation> newlyExcluded = new TreeSet<>(excludedAfter);
            newlyExcluded.removeAll(excludedBefore);
            if (!newlyExcluded.isEmpty()) {
                errors.add("prerequisite cycle detected involving: " + newlyExcluded);
            } else {
                warnings.add("pre-existing prerequisite cycle (not caused by this save): " + excludedAfter);
            }
        }

        return Result.of(errors, warnings);
    }

    private static void validateRanges(ResourceLocation id, ResearchNode node, List<String> errors, List<String> warnings) {
        for (ResearchNode.CostEntry cost : node.cost()) {
            if (cost.amount() < 0) {
                errors.add(id + ": cost amount for " + cost.currency() + " must not be negative (was " + cost.amount() + ")");
            } else if (cost.amount() == 0) {
                // §81: 「+ コスト追加」の初期値が 0 なのでこれをエラーにすると普通の操作が止まる。警告に留める。
                warnings.add(id + ": cost amount for " + cost.currency() + " is 0 (this cost entry has no effect)");
            } else if (cost.amount() > MAX_COST_AMOUNT) {
                errors.add(id + ": cost amount for " + cost.currency() + " must be <= " + MAX_COST_AMOUNT
                        + " (was " + cost.amount() + ")");
            }
        }
        ResearchNode.DisplayInfo display = node.display();
        if (display.title().isBlank()) {
            errors.add(id + ": display.title must not be empty");
        }
        if (display.title().length() > MAX_TEXT_LENGTH) {
            errors.add(id + ": display.title must be at most " + MAX_TEXT_LENGTH + " characters");
        }
        if (display.description().length() > MAX_TEXT_LENGTH) {
            errors.add(id + ": display.description must be at most " + MAX_TEXT_LENGTH + " characters");
        }
        if (Math.abs((long) display.sortHint()) > MAX_SORT_HINT) {
            errors.add(id + ": display.sort_hint must be within +/-" + MAX_SORT_HINT + " (was " + display.sortHint() + ")");
        }
        String idProblem = unsafeIdReason(id);
        if (idProblem != null) {
            errors.add(id + ": unsafe node id - " + idProblem);
        }
    }

    private static Set<ResourceLocation> excludedIds(Map<ResourceLocation, ResearchNode> nodes,
                                                     Map<ResourceLocation, ResearchCurrency> currencies,
                                                     Map<ResourceLocation, ResearchTree> trees) {
        ResolvedResearchGraph graph = ResearchGraphResolver.resolve(nodes, currencies, trees);
        Set<ResourceLocation> excluded = new TreeSet<>();
        for (ResourceLocation id : nodes.keySet()) {
            if (graph.isExcluded(id)) {
                excluded.add(id);
            }
        }
        return excluded;
    }

    private ResearchNodeEditorValidator() {
    }
}
