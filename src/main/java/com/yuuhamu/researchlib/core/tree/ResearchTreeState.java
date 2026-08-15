package com.yuuhamu.researchlib.core.tree;

import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.data.ResearchTree;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Live evaluation of "is research tree X currently enabled" (design doc §13.9). Deliberately NOT
 * cached: re-derives the answer from config + {@link ResearchTreeSelectionSavedData} + the
 * {@code research_tree} registry on every call, so a newly-installed mod's tree (never explicitly
 * decided, §13.9 priority tier 4) or a config edit takes effect immediately without needing an
 * invalidation hook anywhere.
 *
 * <p>Priority order (§13.9, highest first):</p>
 * <ol>
 *   <li>{@code force_disabled_trees} config - always disabled, wins over everything else</li>
 *   <li>{@code force_enabled_trees} config - always enabled (per explicit user instruction this
 *       outranks even a stored {@link ResearchTreeSelectionSavedData} explicit choice)</li>
 *   <li>an explicit entry in {@link ResearchTreeSelectionSavedData} (world-creation choice or
 *       {@code /research tree enable/disable}, neither implemented yet as of this pass)</li>
 *   <li>the tree's own {@code research_tree} JSON {@code default_enabled} - or, if no
 *       {@code research_tree} definition exists at all for that ID (§13.3's "author forgot to
 *       define one" case), {@code true} (undefined = always-on fallback, §13.3)</li>
 * </ol>
 */
public final class ResearchTreeState {

    public static boolean isTreeEnabled(ServerLevel overworld, ResourceLocation treeId) {
        String idStr = treeId.toString();
        if (ResearchLibServerConfig.forceDisabledTrees().contains(idStr)) {
            return false;
        }
        if (ResearchLibServerConfig.forceEnabledTrees().contains(idStr)) {
            return true;
        }
        var explicit = ResearchTreeSelectionSavedData.get(overworld).explicitState(treeId);
        if (explicit.isPresent()) {
            return explicit.get();
        }
        ResearchTree tree = ResearchDataManager.trees().get(treeId);
        return tree == null || tree.defaultEnabled();
    }

    /**
     * Whether {@code nodeId}'s own tree ({@link ResearchNode.DisplayInfo#category()}) is enabled.
     * A nonexistent node is treated as enabled (fail open) - callers that care whether the node
     * itself exists should check that separately (this method only answers the tree question).
     */
    public static boolean isNodeTreeEnabled(ServerLevel overworld, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null) {
            return true;
        }
        return isTreeEnabled(overworld, node.display().category());
    }

    private ResearchTreeState() {
    }
}
