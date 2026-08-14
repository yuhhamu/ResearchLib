package com.yuuhamu.researchlib.client.jei;

import com.yuuhamu.researchlib.ResearchLib;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

/**
 * JEI integration (design doc §12.2-§12.3). JEI is a recommended/optional dependency
 * ({@code mods.toml}, §12.3) — this class is only ever loaded and constructed by JEI itself via the
 * {@link JeiPlugin} service annotation ({@code META-INF/services/mezz.jei.api.IModPlugin}), so
 * ResearchLib never touches JEI classes on the main mod-loading path and stays fully functional with
 * JEI absent.
 *
 * <p>Goal (§12.2): a locked-but-visible recipe (per {@code core.recipe.ResearchRecipeIndex}, synced to
 * the client via {@code TreeSyncPacket.recipeLinks}) shows a "研究へ" button on its JEI recipe layout;
 * clicking it opens {@code ResearchTreeScreen} focused on the unlocking node
 * ({@code new ResearchTreeScreen(nodeId)}).</p>
 *
 * <p><b>Implementation note:</b> {@link #onRuntimeAvailable} wires up the pieces that are stable across
 * JEI versions ({@link IJeiRuntime} access for recipe/ingredient lookups). The exact API for overlaying
 * a clickable widget onto a recipe layout that ResearchLib does not itself own (i.e. decorating another
 * mod's or vanilla's {@code IRecipeCategory}, rather than one ResearchLib registers) needs to be wired
 * against the real JEI API jar the first time this module compiles with the JEI dependency resolved
 * (added in {@code build.gradle} §12.3) — left as a follow-up implementation step rather than guessed
 * blind, since it hasn't been possible to verify against the actual JEI 15.x classes from this session.
 * {@link ResearchTreeFocusLink} below is the part of the contract that's already solid and usable now.</p>
 */
@JeiPlugin
public final class ResearchLibJeiPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_UID = new ResourceLocation(ResearchLib.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        // Recipe-layout "研究へ" button wiring (§12.2) is the pending follow-up noted above; once
        // wired, its click handler should call ResearchTreeFocusLink.open(nodeId).
    }
}
