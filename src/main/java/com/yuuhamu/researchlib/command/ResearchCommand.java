package com.yuuhamu.researchlib.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchTree;
import com.yuuhamu.researchlib.core.tree.ResearchTreeSelectionSavedData;
import com.yuuhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.Optional;

/**
 * {@code /research tree enable|disable|status} (design doc §13.9/§15.2). This is currently the
 * only implemented subtree of the eventual {@code /research} command family (§15.2) - the
 * progress-operation subcommands ({@code grant}/{@code revoke}/{@code reset}/{@code query}) remain
 * unimplemented (§16.1 item 7, task #24), since they weren't needed to close out §13.9's live
 * evaluation loop (this command is what actually calls {@link ResearchTreeSelectionSavedData
 * #setExplicit}, whose API §13.9/Phase 3.8 built in expecting exactly this consumer).
 *
 * <p>Permission: op level 2 (§15.2), same as every other subcommand this design doc has
 * planned for {@code /research}.</p>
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
                                        .executes(ResearchCommand::statusOne)))));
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

    private ResearchCommand() {
    }
}
