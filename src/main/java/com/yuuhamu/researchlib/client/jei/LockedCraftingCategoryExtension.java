package com.yuuhamu.researchlib.client.jei;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.CraftingRecipe;

import java.util.List;

/**
 * Overlays a small clickable "研究へ" (go to research) icon on any {@link CraftingRecipe} JEI shows
 * that ResearchLib gates behind a research node (design doc §12.2). Registered only for recipes
 * matching {@code ResearchRecipeIndex#isGated} via the predicate overload of
 * {@code IExtendableRecipeCategory#addCategoryExtension} in
 * {@link ResearchLibJeiPlugin#registerVanillaCategoryExtensions}, so ungated recipes keep using
 * JEI's own default extension untouched.
 *
 * <p><b>Implementation note (verified against the actual JEI 15.48.0.179 jar via {@code javap},
 * 2026-08-14):</b> this extends JEI's own internal
 * {@code mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension} (a {@code public}
 * class with a {@code public} constructor) rather than reimplementing {@code setRecipe}'s
 * ingredient-grid layout by hand, because that layout's shaped/shapeless width/height resolution
 * delegates to an internal per-loader platform helper that is not exposed via the public
 * {@code mezz.jei.api} package. This is a deliberate, documented risk: {@code mezz.jei.library.*} is
 * JEI's implementation package, not its versioned API surface, so a future JEI release could rename
 * or remove this class and break compilation against a newer JEI version. If that happens, the
 * fallback is to hand-roll {@code setRecipe} against the public
 * {@code mezz.jei.api.gui.ingredient.ICraftingGridHelper} instead, accepting a best-effort
 * width/height guess for shapeless recipes (shaped recipes can use
 * {@code ShapedRecipe#getWidth()}/{@code getHeight()} directly, which stays public API).</p>
 *
 * <p>Only {@link #drawInfo}, {@link #getTooltipStrings}, and {@link #handleInput} are overridden —
 * these three default methods are exactly the "info icon" extension point
 * {@code IRecipeCategoryExtension} has long exposed for a small clickable overlay on a recipe
 * layout (the same mechanism JEI's own built-in recipes use for their "(i)" info icons), so no
 * widget-builder code is needed. {@code drawInfo} receives the recipe layout's pixel
 * width/height; {@code getTooltipStrings}/{@code handleInput} do not, so the last-seen width is
 * cached in {@link #lastWidth} — safe because JEI constructs a fresh extension instance per recipe
 * layout via the registered factory.</p>
 *
 * <p><b>Not yet in-game click-tested</b> as of 2026-08-14 (this session had no way to interact with
 * a running client); the API surface and method contracts are verified against the real JEI jar, but
 * end-to-end verification (does the icon actually render/click as expected in a live recipe layout)
 * is a follow-up.</p>
 */
public final class LockedCraftingCategoryExtension<T extends CraftingRecipe> extends CraftingCategoryExtension<T> {

    private static final int ICON_SIZE = 9;

    private int lastWidth;

    public LockedCraftingCategoryExtension(T recipe) {
        super(recipe);
    }

    @Override
    public void drawInfo(int width, int height, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        this.lastWidth = width;
        int x = width - ICON_SIZE;
        boolean hovered = isHovering(width, mouseX, mouseY);
        guiGraphics.fill(x, 0, x + ICON_SIZE, ICON_SIZE, hovered ? 0xFFFFD700 : 0x80000000);
        guiGraphics.drawString(Minecraft.getInstance().font, "?", x + 2, 1, hovered ? 0xFF000000 : 0xFFFFFFFF);
    }

    @Override
    public List<Component> getTooltipStrings(double mouseX, double mouseY) {
        if (isHovering(lastWidth, mouseX, mouseY)) {
            return List.of(Component.translatable("research_lib.jei.go_to_research"));
        }
        return List.of();
    }

    @Override
    public boolean handleInput(double mouseX, double mouseY, InputConstants.Key key) {
        if (key.getType() == InputConstants.Type.MOUSE && key.getValue() == 0 && isHovering(lastWidth, mouseX, mouseY)) {
            ResearchTreeFocusLink.openForRecipe(getRegistryName());
            return true;
        }
        return false;
    }

    private boolean isHovering(int width, double mouseX, double mouseY) {
        double x = width - ICON_SIZE;
        return mouseX >= x && mouseX < x + ICON_SIZE && mouseY >= 0 && mouseY < ICON_SIZE;
    }
}
