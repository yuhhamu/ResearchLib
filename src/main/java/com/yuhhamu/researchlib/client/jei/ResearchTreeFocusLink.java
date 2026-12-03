package com.yuhhamu.researchlib.client.jei;

import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.client.ResearchTreeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * The click behavior for JEI's locked-recipe badge (design doc §12.2): opens
 * {@link ResearchTreeScreen} panned to, and with its detail panel showing, the node that unlocks the
 * recipe. Kept separate from {@link ResearchLibJeiPlugin} so it has no JEI-API surface of its own and
 * can be called from plain Java without needing JEI types in its signature.
 *
 * <p>§63: the target node now comes from {@link ClientRecipeLockView#blockingNodeFor} - a node that
 * actually {@code reveals} the recipe, preferring one the player can start researching immediately
 * (§62.2's rule) - instead of {@code TreeSyncPacket.recipeLinks}' representative <em>locking</em>
 * node, which §14.2 allows to be a node that never grants the recipe. That representative is still
 * used as a last-resort fallback so a gated-but-unrevealed recipe's button still goes somewhere.</p>
 */
public final class ResearchTreeFocusLink {

    /** Opens the research tree screen focused on {@code recipeId}'s unlocking node, if known. */
    public static void openForRecipe(ResourceLocation recipeId) {
        ResourceLocation nodeId = ClientRecipeLockView.blockingNodeFor(recipeId);
        if (nodeId == null) {
            nodeId = ClientResearchTreeData.nodeForRecipe(recipeId);
        }
        if (nodeId != null && ClientResearchTreeData.node(nodeId) != null) {
            Minecraft.getInstance().setScreen(new ResearchTreeScreen(nodeId));
        }
    }

    /**
     * §73.15: opens the tree on a node chosen by the caller. Brewing has no recipe id to look up, so
     * {@link LockedBrewingCategoryDecorator} resolves the node itself and hands it over here.
     */
    public static void openForNode(ResourceLocation nodeId) {
        if (nodeId != null && ClientResearchTreeData.node(nodeId) != null) {
            Minecraft.getInstance().setScreen(new ResearchTreeScreen(nodeId));
        }
    }

    private ResearchTreeFocusLink() {
    }
}
