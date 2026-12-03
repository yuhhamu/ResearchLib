package com.yuhhamu.researchlib.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.ResearchTree;
import com.yuhhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuhhamu.researchlib.core.lock.LockIndices;
import com.yuhhamu.researchlib.core.lock.LockStatusQuery;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchWork;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.core.tree.ResearchTreeSelectionSavedData;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import com.yuhhamu.researchlib.network.NetworkHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * {@code /research} root command family (design doc §15.2). Two subtrees:
 *
 * <ul>
 *     <li>{@code tree enable|disable|status} (§13.9) - implemented since Phase 3.10.</li>
 *     <li>{@code grant|revoke|reset|query} (progress-operation subcommands, §15.2) - implemented
 *     here (Phase 3.14). All four operate on {@link EntityArgument#players()} targets but resolve
 *     each target down to its {@link ResearchScopeResolver}-resolved scope key before acting
 *     (§6.5) - a mutating operation is applied at most once per distinct scope even if multiple
 *     targets share one (e.g. an FTB Teams team), so team-scoped {@code unlocks} effects (item
 *     grants, fired events) are never double-applied.</li>
 * </ul>
 *
 * <p>Permission: op level 2 for every subcommand (§15.2), same as vanilla's {@code /gamerule}.</p>
 */
public final class ResearchCommand {

    /**
     * §81 (2026-10-31): {@code treeId}/{@code node} 引数の補完。
     *
     * <p>補完が無かったため、{@code /research tree enable <存在しないID>} が黙って成功し
     * {@link ResearchTreeSelectionSavedData} に実在しないツリーのエントリを作って永久に残していた
     * (タイポ1つで誰も気付けないゴミが増える)。{@code revoke}/{@code query} の {@code node} も
     * 同様で、ノード名を正確に覚えていないと使えないコマンドだった。</p>
     */
    private static final SuggestionProvider<CommandSourceStack> TREE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggestResource(ResearchDataManager.trees().keySet(), builder);
    private static final SuggestionProvider<CommandSourceStack> NODE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggestResource(ResearchDataManager.nodes().keySet(), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("research")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("tree")
                        .then(Commands.literal("enable")
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .suggests(TREE_SUGGESTIONS)
                                        .executes(ctx -> setTreeExplicit(ctx, true))))
                        .then(Commands.literal("disable")
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .suggests(TREE_SUGGESTIONS)
                                        .executes(ctx -> setTreeExplicit(ctx, false))))
                        .then(Commands.literal("status")
                                .executes(ResearchCommand::statusAll)
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .suggests(TREE_SUGGESTIONS)
                                        .executes(ResearchCommand::statusOne))))
                .then(Commands.literal("grant")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .suggests(NODE_SUGGESTIONS)
                                        .executes(ResearchCommand::grant))))
                .then(Commands.literal("revoke")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .suggests(NODE_SUGGESTIONS)
                                        .executes(ResearchCommand::revoke))))
                // §81: reset は取り消し不可の全消去なので 'confirm' リテラルを必須にした。
                .then(Commands.literal("reset")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ResearchCommand::resetNeedsConfirm)
                                .then(Commands.literal("confirm")
                                        .executes(ResearchCommand::reset))))
                .then(Commands.literal("query")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> query(ctx, null))
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .suggests(NODE_SUGGESTIONS)
                                        .executes(ctx -> query(ctx, ResourceLocationArgument.getId(ctx, "node"))))))
                .then(Commands.literal("locks")
                        .executes(ResearchCommand::locks))
                .then(Commands.literal("editor")
                        .executes(ResearchCommand::editor)));
    }

    /**
     * §13.9: writes the explicit choice regardless of whether a force config currently overrides
     * it (so the value is ready to take effect the moment that force config entry is removed), but
     * warns the operator when the write won't actually change the live-evaluated result right now.
     */
    private static int setTreeExplicit(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation treeId = ResourceLocationArgument.getId(ctx, "treeId");
        // §81: 未知のツリーIDは拒否する。以前は黙って SavedData にエントリを作り、
        // そのタイポがワールドに永久に残り続けていた(/research tree status にも出てこない)。
        if (!ResearchDataManager.trees().containsKey(treeId)) {
            source.sendFailure(Component.translatable("research_lib.command.tree.unknown_hint", treeId.toString()));
            return 0;
        }
        ServerLevel overworld = source.getServer().overworld();
        ResearchTreeSelectionSavedData.get(overworld).setExplicit(treeId, enabled);
        // §52: the lock indices are scoped to enabled trees, so a live toggle must rebuild them and
        // re-converge every online player's recipe book (previously nothing was refreshed here).
        LockIndices.rebuildAll(overworld);
        LockIndices.resyncAllRecipeBooks(source.getServer());

        String idStr = treeId.toString();
        boolean forcedOff = ResearchLibServerConfig.forceDisabledTrees().contains(idStr);
        boolean forcedOn = ResearchLibServerConfig.forceEnabledTrees().contains(idStr);
        // §94: 英語圏の利用者向けに、メッセージはすべて翻訳キーにした(以前は日本語の直書き)。
        Component verb = Component.translatable(enabled ? "research_lib.command.state.enabled" : "research_lib.command.state.disabled");
        if (forcedOff || forcedOn) {
            Component forced = Component.translatable(forcedOff ? "research_lib.command.tree.source.force_off" : "research_lib.command.tree.source.force_on");
            source.sendSuccess(() -> Component.translatable("research_lib.command.tree.set_but_forced", idStr, verb, forced), true);
        } else {
            source.sendSuccess(() -> Component.translatable("research_lib.command.tree.set", idStr, verb), true);
        }
        return 1;
    }

    private static int statusAll(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel overworld = source.getServer().overworld();
        Map<ResourceLocation, ResearchTree> trees = ResearchDataManager.trees();
        if (trees.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("research_lib.command.tree.none"), false);
            return 0;
        }
        trees.keySet().stream().sorted().forEach(id ->
                source.sendSuccess(() -> statusLine(overworld, id), false));
        return trees.size();
    }

    private static int statusOne(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation treeId = ResourceLocationArgument.getId(ctx, "treeId");
        // §81: 未知のツリーIDを「既定値(定義なし=有効)」として報告すると、タイポに気付けない。
        if (!ResearchDataManager.trees().containsKey(treeId)) {
            source.sendFailure(Component.translatable("research_lib.command.tree.unknown", treeId.toString()));
            return 0;
        }
        ServerLevel overworld = source.getServer().overworld();
        source.sendSuccess(() -> statusLine(overworld, treeId), false);
        return 1;
    }

    /** §13.9's 4-tier priority, surfaced as a human-readable "which tier decided this" label. */
    private static Component statusLine(ServerLevel overworld, ResourceLocation treeId) {
        boolean enabled = ResearchTreeState.isTreeEnabled(overworld, treeId);
        Component sourceLabel = resolveSourceLabel(overworld, treeId);
        return Component.translatable("research_lib.command.tree.status_line", treeId.toString(),
                Component.translatable(enabled ? "research_lib.command.state.enabled" : "research_lib.command.state.disabled"),
                sourceLabel);
    }

    private static Component resolveSourceLabel(ServerLevel overworld, ResourceLocation treeId) {
        String idStr = treeId.toString();
        if (ResearchLibServerConfig.forceDisabledTrees().contains(idStr)) {
            return Component.translatable("research_lib.command.tree.source.force_off");
        }
        if (ResearchLibServerConfig.forceEnabledTrees().contains(idStr)) {
            return Component.translatable("research_lib.command.tree.source.force_on");
        }
        Optional<Boolean> explicit = ResearchTreeSelectionSavedData.get(overworld).explicitState(treeId);
        if (explicit.isPresent()) {
            return Component.translatable("research_lib.command.tree.source.explicit");
        }
        return Component.translatable("research_lib.command.tree.source.default");
    }

    /** {@code /research grant <targets> <node>} (§15.2): force-unlock, no cost consumed. */
    private static int grant(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ResourceLocation nodeId = ResourceLocationArgument.getId(ctx, "node");
        ServerLevel overworld = source.getServer().overworld();

        if (!ResearchDataManager.nodes().containsKey(nodeId)) {
            source.sendFailure(Component.translatable("research_lib.command.node.unknown", nodeId.toString()));
            return 0;
        }

        int changed = 0;
        for (UUID scopeKey : resolveDistinctScopes(targets)) {
            if (ResearchProgressStore.adminGrant(overworld, scopeKey, nodeId)) {
                changed++;
            }
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
        int finalChanged = changed;
        source.sendSuccess(() -> Component.translatable("research_lib.command.grant.done", nodeId.toString(), finalChanged), true);
        return changed;
    }

    /** {@code /research revoke <targets> <node>} (§15.2): does NOT roll back unlocks effects. */
    private static int revoke(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ResourceLocation nodeId = ResourceLocationArgument.getId(ctx, "node");
        ServerLevel overworld = source.getServer().overworld();

        // §81: grant と同じ存在チェック。以前は無かったため、ノード名のタイポでも
        // 「0件のスコープから取り消しました」としか出ず、「そのスコープがまだ解禁していない」のと
        // 「IDを間違えた」のが区別できなかった。
        if (!ResearchDataManager.nodes().containsKey(nodeId)) {
            source.sendFailure(Component.translatable("research_lib.command.node.unknown", nodeId.toString()));
            return 0;
        }

        int changed = 0;
        for (UUID scopeKey : resolveDistinctScopes(targets)) {
            if (ResearchProgressStore.adminRevoke(overworld, scopeKey, nodeId)) {
                changed++;
            }
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
        int finalChanged = changed;
        source.sendSuccess(() -> Component.translatable("research_lib.command.revoke.done", nodeId.toString(), finalChanged), true);
        return changed;
    }

    /**
     * §81 (2026-10-31): {@code confirm} を付けずに {@code /research reset <targets>} を叩いたとき。
     * 以前はこの形がそのまま「取り消し不可の全消去」を無確認で実行していた - 補完候補の中に
     * {@code reset} が並んでいる以上、タブ補完 + Enter の事故が起こりうる形だった。
     */
    private static int resetNeedsConfirm(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendFailure(Component.translatable("research_lib.command.reset.needs_confirm"));
        return 0;
    }

    /** {@code /research reset <targets> confirm} (§15.2): wipes all progress, irreversible (§81: confirm 必須). */
    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ServerLevel overworld = source.getServer().overworld();

        Set<UUID> scopes = resolveDistinctScopes(targets);
        for (UUID scopeKey : scopes) {
            ResearchProgressStore.adminReset(overworld, scopeKey);
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
        int count = scopes.size();
        source.sendSuccess(() -> Component.translatable("research_lib.command.reset.done", count), true);
        return count;
    }

    /** {@code /research query <targets> [<node>]} (§15.2): read-only, one line per target player. */
    private static int query(CommandContext<CommandSourceStack> ctx, ResourceLocation nodeFilter) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ServerLevel overworld = source.getServer().overworld();

        for (ServerPlayer player : targets) {
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
            if (nodeFilter != null) {
                source.sendSuccess(() -> queryNodeLine(player, nodeFilter, progress), false);
            } else {
                source.sendSuccess(() -> queryOverviewLine(player, progress), false);
            }
        }
        return targets.size();
    }

    /**
     * {@code /research locks} (design doc §28.3): op-only debug tool - snapshots every currently
     * gated recipe/element/action/brewing lock for the *executing* player's own scope (§28.3's "実
     * データ準拠", "現在ログイン中のプレイヤーの実際のスコープ進捗" - the dev/modpack-author
     * running the command, testing their own progress) and sends it as a single
     * {@code LockStatusSyncPacket}, which the client opens {@code ResearchLockStatusScreen} from on
     * receipt. Reuses only already-established judgement logic ({@link LockStatusQuery}, §28.4) -
     * no new lock decision code is introduced by this command.
     */
    private static int locks(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel overworld = source.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        var packet = LockStatusQuery.build(overworld, scopeKey);
        NetworkHandler.sendLockStatus(player, packet);
        source.sendSuccess(() -> Component.translatable("research_lib.command.locks.sent"), false);
        return 1;
    }

    /**
     * {@code /research editor} - reinstates the "research tree editor" tool at its original intent
     * (ゲーム内で研究ツリー(research_node)を作成できるツール), op-only via the shared parent
     * {@code .requires(...)} exactly like {@code /research locks}. Sends the current editor
     * snapshot ({@link NetworkHandler#buildEditorSyncPacket()}), which the client opens {@code
     * ResearchNodeEditorScreen} from on receipt (mirrors {@link #locks}).
     */
    private static int editor(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        NetworkHandler.sendEditorSync(player, NetworkHandler.buildEditorSyncPacket());
        source.sendSuccess(() -> Component.translatable("research_lib.command.editor.opened"), false);
        return 1;
    }

    private static Component queryNodeLine(ServerPlayer player, ResourceLocation nodeId, ScopeProgress progress) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null) {
            return Component.translatable("research_lib.command.query.unknown_node", player.getGameProfile().getName(), nodeId.toString());
        }
        boolean unlocked = progress.unlockedNodes().contains(nodeId);
        // §71 (F-7): a levelled node is "解禁済み" from level 1 on and still researchable, so the
        // level line is reported separately and the cost breakdown below is no longer suppressed
        // just because the node counts as unlocked.
        int completedLevels = progress.getCompletedLevels(nodeId);
        int currentLevel = completedLevels + 1;
        boolean moreLevels = node.hasLevelAfter(completedLevels);
        StringBuilder sb = new StringBuilder();
        if (node.isLevelled()) {
            sb.append(" [Lv").append(Math.min(currentLevel, node.levels().get().infinite() ? currentLevel : node.levels().get().maxLevel()));
            sb.append(node.levels().get().infinite() ? "/∞]" : "/" + node.levels().get().maxLevel() + "]");
        }
        if (!unlocked || moreLevels) {
            if (node.scienceCost().isPresent()) {
                // §42: cycle-based progress display for a science_pack_cost node.
                // §71: the current level's scaled cycle count.
                var sp = node.scienceCost().get();
                // §74: cycles are derived from the scope's shared work pool now; the remainder is
                // shown too, since that sub-cycle progress is exactly what used to be invisible.
                int cmdTicksPerUnit = node.effectiveProcessingTicks(currentLevel);
                long cmdWork = progress.getScienceWork(nodeId);
                sb.append(" (packs=").append(sp.packs()).append(", ")
                        .append(ResearchWork.cycles(cmdWork, cmdTicksPerUnit)).append("/").append(node.effectiveTimes(currentLevel))
                        .append(" cycles, ").append(Math.round(ResearchWork.unitFraction(cmdWork, cmdTicksPerUnit) * 100)).append("% into the next)");
            } else {
                ResolvedResearchGraph graph = ResearchDataManager.graph();
                List<ResearchNode.CostEntry> cost = graph.costOf(nodeId);
                if (!cost.isEmpty()) {
                    sb.append(" (");
                    sb.append(cost.stream()
                            .map(c -> c.currency() + ": " + progress.getNodeCurrency(nodeId, c.currency()) + "/" + c.amount())
                            .collect(Collectors.joining(", ")));
                    sb.append(")");
                }
            }
        }
        return Component.translatable("research_lib.command.query.node_line", player.getGameProfile().getName(), nodeId.toString(),
                Component.translatable(unlocked ? "research_lib.command.query.unlocked" : "research_lib.command.query.locked"),
                sb.toString());
    }

    private static Component queryOverviewLine(ServerPlayer player, ScopeProgress progress) {
        Component selected = progress.activeNode().<Component>map(id -> Component.literal(id.toString()))
                .orElse(Component.translatable("research_lib.command.query.none"));
        Component queue = progress.queue().isEmpty() ? Component.translatable("research_lib.command.query.empty")
                : Component.literal(progress.queue().stream().map(ResourceLocation::toString).collect(Collectors.joining(", ")));
        return Component.translatable("research_lib.command.query.overview", player.getGameProfile().getName(),
                progress.unlockedNodes().size(), selected, queue);
    }

    /** Dedupes targets down to distinct §6.5 scope keys, preserving first-seen order for stable output. */
    private static Set<UUID> resolveDistinctScopes(Collection<ServerPlayer> players) {
        Set<UUID> scopes = new LinkedHashSet<>();
        for (ServerPlayer player : players) {
            scopes.add(ResearchScopeResolver.get().resolveScopeKey(player));
        }
        return scopes;
    }

    private ResearchCommand() {
    }
}
