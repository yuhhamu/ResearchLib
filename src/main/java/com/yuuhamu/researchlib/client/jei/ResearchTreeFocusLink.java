package com.yuuhamu.researchlib.client.jei;

import com.yuuhamu.researchlib.client.ClientResearchTreeData;
import com.yuuhamu.researchlib.client.ResearchTreeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * The click behavior for JEI's "研究へ" button on a locked recipe (design doc §12.2): opens
 * {@link ResearchTreeScreen} panned/highlighted on the node that unlocks the recipe. Kept separate
 * from {@link ResearchLibJeiPlugin} so it has no JEI-API surface of its own and can be called from
 * plain Java (a JEI widget click handler, once wired) without needing JEI types in its signature.
 */
public final class ResearchTreeFocusLink {

    /** Opens the research tree screen focused on {@code recipeId}'s unlocking node, if known. */
    public static void openForRecipe(ResourceLocation recipeId) {
        ResourceLocation nodeId = ClientResearchTreeData.nodeForRecipe(recipeId);
        if (nodeId != null) {
            Minecraft.getInstance().setScreen(new ResearchTreeScreen(nodeId));
        }
    }

    private ResearchTreeFocusLink() {
    }
}
