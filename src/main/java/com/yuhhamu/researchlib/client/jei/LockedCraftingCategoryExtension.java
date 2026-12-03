package com.yuhhamu.researchlib.client.jei;

import com.mojang.blaze3d.platform.InputConstants;
import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;

import java.util.ArrayList;
import java.util.List;

/**
 * Marks a JEI crafting recipe that ResearchLib currently has locked, and offers a one-click jump to
 * the research node that would unlock it (design doc §12.2; the recipe itself is never hidden from
 * JEI - §12.1/§12.2's "JEIは常に閲覧可能" rule).
 *
 * <p><b>What this looked like before §63.</b> §12.4 drew a small "?" box in the top-right corner of
 * every <em>gated</em> recipe, whether or not it was actually locked for the player right now, and
 * §52.7 found that the extension had never been reachable at all (JEI rejected the
 * {@code CraftingRecipe.class} registration as a duplicate, so the button had never once rendered).
 * With that registration fixed the "?" would have appeared - but permanently, on every gated recipe,
 * saying nothing about lock state, and its click target came from the representative <em>locking</em>
 * node, which §14.2 allows to be a node that never reveals the recipe. §63 replaces it with a
 * state-driven marker.</p>
 *
 * <p><b>Now.</b> Nothing at all is drawn for a recipe that is not gated, or that the player has
 * already unlocked - an unlocked recipe should look exactly like any other. A recipe that is locked
 * <em>right now</em> ({@link ClientRecipeLockView#isLocked}, evaluated per frame so it clears the
 * instant the research completes) gets a red outline around the whole recipe layout plus a "ロック中"
 * badge in the top-right corner; hovering the badge explains which node unlocks it, and clicking it
 * opens the research tree focused on that node ({@link ResearchTreeFocusLink}).</p>
 *
 * <p><b>JEI plumbing (verified with {@code javap} against the real jei-1.20.1-forge-15.48.0.179 jar,
 * 2026-09-08).</b> {@code CraftingRecipeCategory#draw} calls
 * {@code ICraftingCategoryExtension#drawInfo(width, height, ...)} with the <em>category's</em> 116x54
 * size (not a per-recipe size), then draws its arrow on top; {@code #getTooltip(ITooltipBuilder,..)}
 * has a default implementation in {@code IRecipeCategoryExtension} that delegates straight to
 * {@link #getTooltipStrings}, so overriding the older list-returning method still works; and
 * {@code #handleInput} is forwarded verbatim. JEI's own
 * {@code mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension} - which this class
 * extends to inherit the ingredient-grid layout ({@code setRecipe}/{@code getWidth}/{@code getHeight})
 * rather than re-deriving it from JEI-internal platform helpers - overrides <em>none</em> of those
 * three, so these overrides add behaviour without replacing any (the documented internal-package
 * risk of subclassing it is unchanged: {@code mezz.jei.library.*} is implementation, not API).</p>
 *
 * <p>{@code drawInfo} is the only one of the three that receives the layout width, so it is cached in
 * {@link #lastWidth} for the tooltip/click hit-tests - safe because JEI builds one extension instance
 * per recipe (cached in an {@code IdentityHashMap} inside {@code ExtendableRecipeCategoryHelper}).</p>
 */
public final class LockedCraftingCategoryExtension<T extends CraftingRecipe> extends CraftingCategoryExtension<T> {

    private int lastWidth;

    public LockedCraftingCategoryExtension(T recipe) {
        super(recipe);
    }

    @Override
    public void drawInfo(int width, int height, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        this.lastWidth = width;
        if (!isLocked()) {
            return;
        }
        // §73.16: the frame/chip geometry moved into LockedRecipeOverlay so crafting and brewing
        // share one look. The chip now overhangs the card's top-right corner instead of sitting
        // inside it, which is also why the §65 shapeless-icon dodge is gone: the icon occupies
        // y=0..9 *inside* the card and the chip now ends above y=0.
        LockedRecipeOverlay.draw(guiGraphics, width, height,
                LockedRecipeOverlay.isHoveringBadge(width, mouseX, mouseY));
    }

    @Override
    public List<Component> getTooltipStrings(double mouseX, double mouseY) {
        if (!isLocked() || !LockedRecipeOverlay.isHoveringBadge(lastWidth, mouseX, mouseY)) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(3);
        lines.add(Component.translatable("research_lib.jei.locked.tooltip").withStyle(ChatFormatting.RED));
        String nodeTitle = ClientRecipeLockView.blockingNodeTitle(recipeId());
        if (nodeTitle != null) {
            lines.add(Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                    .withStyle(ChatFormatting.YELLOW));
        }
        lines.add(Component.translatable("research_lib.jei.go_to_research").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    @Override
    public boolean handleInput(double mouseX, double mouseY, InputConstants.Key key) {
        if (key.getType() == InputConstants.Type.MOUSE && key.getValue() == 0
                && isLocked() && LockedRecipeOverlay.isHoveringBadge(lastWidth, mouseX, mouseY)) {
            ResearchTreeFocusLink.openForRecipe(recipeId());
            return true;
        }
        return false;
    }

    private ResourceLocation recipeId() {
        return getRegistryName();
    }

    /** Live lock state for this recipe, re-read every frame so an unlock clears the marker at once. */
    private boolean isLocked() {
        ResourceLocation id = recipeId();
        return id != null && ClientRecipeLockView.isLocked(id);
    }

}
