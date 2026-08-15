package com.yuuhamu.researchlib.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.data.ResearchTree;
import com.yuuhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import com.yuuhamu.researchlib.core.tree.ResearchTreeSelectionSavedData;
import com.yuuhamu.researchlib.core.tree.ResearchTreeState;
import com.yuuhamu.researchlib.network.NetworkHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("research")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("tree")
                        .then(Commands.literal("enable")
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .executes(ctx -> setTreeExplicit(ctx, true))))
                        .then(Commands.literal("disable")
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .executes(ctx -> setTreeExplicit(ctx, false))))
                        .then(Commands.literal("status")
                                .executes(ResearchCommand::statusAll)
                                .then(Commands.argument("treeId", ResourceLocationArgument.id())
                                        .executes(ResearchCommand::statusOne))))
                .then(Commands.literal("grant")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .executes(ResearchCommand::grant))))
                .then(Commands.literal("revoke")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .executes(ResearchCommand::revoke))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ResearchCommand::reset)))
                .then(Commands.literal("query")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> query(ctx, null))
                                .then(Commands.argument("node", ResourceLocationArgument.id())
                                        .executes(ctx -> query(ctx, ResourceLocationArgument.getId(ctx, "node")))))));
    }

    /**
     * §13.9: writes the explicit choice regardless of whether a force config currently overrides
     * it (so the value is ready to take effect the moment that force config entry is removed), but
     * warns the operator when the write won't actually change the live-evaluated result right now.
     */
    private static int setTreeExplicit(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation treeId = ResourceLocationArgument.getId(ctx, "treeId");
        ServerLevel overworld = source.getServer().overworld();
        ResearchTreeSelectionSavedData.get(overworld).setExplicit(treeId, enabled);

        String idStr = treeId.toString();
        boolean forcedOff = ResearchLibServerConfig.forceDisabledTrees().contains(idStr);
        boolean forcedOn = ResearchLibServerConfig.forceEnabledTrees().contains(idStr);
        String verb = enabled ? "有効" : "無効";
        if (forcedOff || forcedOn) {
            String forcedVerb = forcedOff ? "OFF" : "ON";
            source.sendSuccess(() -> Component.literal(
                    "研究ツリー " + idStr + " を" + verb + "に設定しましたが、"
                            + "このツリーは現在サーバー設定で強制" + forcedVerb
                            + "にされているため、この変更は反映されません。"
            ), true);
        } else {
            source.sendSuccess(() -> Component.literal(
                    "研究ツリー " + idStr + " を" + verb + "にしました。"
            ), true);
        }
        return 1;
    }

    private static int statusAll(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel overworld = source.getServer().overworld();
        Map<ResourceLocation, ResearchTree> trees = ResearchDataManager.trees();
        if (trees.isEmpty()) {
            source.sendSuccess(() -> Component.literal("導入済みの研究ツリー定義がありません。"), false);
            return 0;
        }
        trees.keySet().stream().sorted().forEach(id ->
                source.sendSuccess(() -> statusLine(overworld, id), false));
        return trees.size();
    }

    private static int statusOne(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation treeId = ResourceLocationArgument.getId(ctx, "treeId");
        ServerLevel overworld = source.getServer().overworld();
        source.sendSuccess(() -> statusLine(overworld, treeId), false);
        return 1;
    }

    /** §13.9's 4-tier priority, surfaced as a human-readable "which tier decided this" label. */
    private static Component statusLine(ServerLevel overworld, ResourceLocation treeId) {
        boolean enabled = ResearchTreeState.isTreeEnabled(overworld, treeId);
        String sourceLabel = resolveSourceLabel(overworld, treeId);
        return Component.literal(treeId + ": " + (enabled ? "有効" : "無効") + " (" + sourceLabel + ")");
    }

    private static String resolveSourceLabel(ServerLevel overworld, ResourceLocation treeId) {
        String idStr = treeId.toString();
        if (ResearchLibServerConfig.forceDisabledTrees().contains(idStr)) {
            return "強制OFF設定";
        }
        if (ResearchLibServerConfig.forceEnabledTrees().contains(idStr)) {
            return "強制ON設定";
        }
        Optional<Boolean> explicit = ResearchTreeSelectionSavedData.get(overworld).explicitState(treeId);
        if (explicit.isPresent()) {
            return "手動設定(/research tree enable|disable)";
        }
        return "既定値(research_tree定義のdefault_enabled)";
    }

    /** {@code /research grant <targets> <node>} (§15.2): force-unlock, no cost consumed. */
    private static int grant(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ResourceLocation nodeId = ResourceLocationArgument.getId(ctx, "node");
        ServerLevel overworld = source.getServer().overworld();

        if (!ResearchDataManager.nodes().containsKey(nodeId)) {
            source.sendFailure(Component.literal("研究ノード " + nodeId + " は存在しません。"));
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
        source.sendSuccess(() -> Component.literal(
                "研究ノード " + nodeId + " を " + finalChanged + " 件のスコープに強制解禁しました"
                        + "(コストは消費されていません。unlocks/locks解除効果はその場で適用されました)。"
        ), true);
        return changed;
    }

    /** {@code /research revoke <targets> <node>} (§15.2): does NOT roll back unlocks effects. */
    private static int revoke(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        ResourceLocation nodeId = ResourceLocationArgument.getId(ctx, "node");
        ServerLevel overworld = source.getServer().overworld();

        int changed = 0;
        for (UUID scopeKey : resolveDistinctScopes(targets)) {
            if (ResearchProgressStore.adminRevoke(overworld, scopeKey, nodeId)) {
                changed++;
            }
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
        int finalChanged = changed;
        source.sendSuccess(() -> Component.literal(
                "研究ノード " + nodeId + " の解禁状態を " + finalChanged + " 件のスコープから取り消しました。"
                        + "unlocks効果(アイテム付与・イベント発火等)の巻き戻しは行われないため、注意して使用してください。"
        ), true);
        return changed;
    }

    /** {@code /research reset <targets>} (§15.2): wipes all progress, no confirmation, irreversible. */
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
        source.sendSuccess(() -> Component.literal(
                count + " 件のスコープの研究進捗を全消去しました。この操作は取り消せません。"
        ), true);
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

    private static Component queryNodeLine(ServerPlayer player, ResourceLocation nodeId, ScopeProgress progress) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null) {
            return Component.literal(player.getGameProfile().getName() + ": 研究ノード " + nodeId + " は存在しません。");
        }
        boolean unlocked = progress.unlockedNodes().contains(nodeId);
        StringBuilder sb = new StringBuilder();
        sb.append(player.getGameProfile().getName()).append(" / ").append(nodeId).append(": ")
                .append(unlocked ? "解禁済み" : "未解禁");
        if (!unlocked) {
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
        return Component.literal(sb.toString());
    }

    private static Component queryOverviewLine(ServerPlayer player, ScopeProgress progress) {
        String selected = progress.selectedNode().map(ResourceLocation::toString).orElse("(なし)");
        String queue = progress.queue().isEmpty() ? "(空)"
                : progress.queue().stream().map(ResourceLocation::toString).collect(Collectors.joining(", "));
        return Component.literal(player.getGameProfile().getName() + ": 解禁済み " + progress.unlockedNodes().size()
                + "件 / 選択中: " + selected + " / キュー: " + queue);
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
