package com.yuhhamu.researchlib.client.jei;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * §73.16 (2026-09-12, user request 「レシピカード全体を囲むような枠」「右上に飛び出ているロック中表記」):
 * the shared look of ResearchLib's "this recipe is locked" marker in JEI, so the crafting extension
 * ({@link LockedCraftingCategoryExtension}) and the brewing decorator
 * ({@link LockedBrewingCategoryDecorator}) cannot drift apart.
 *
 * <p><b>What changed from §63/§65.</b> The marker used to be a 1px outline drawn exactly on the
 * category's own bounds with the 「ロック中」 chip tucked <em>inside</em> the top-right corner - which
 * put it in the same few pixels as the recipe's own content (and, on a shapeless recipe, under JEI's
 * shapeless icon, which §65 had to dodge by shifting the chip left). Now the frame is a 2px band
 * drawn {@link #FRAME_MARGIN}px <em>outside</em> those bounds, so it reads as surrounding the whole
 * card rather than hugging the ingredients, and the chip straddles that frame's top-right corner:
 * half of it sits above the top edge and it overhangs the right edge, so it never overlaps recipe
 * content and no longer needs the shapeless-icon dodge (the icon lives at {@code y = 0..9} inside
 * the card, the chip now ends at {@code y = -FRAME_MARGIN + BADGE_OVERLAP}).</p>
 *
 * <p>Everything is drawn in the category's own coordinate space, where {@code (0,0)} is the
 * category's top-left - negative coordinates are the padding JEI leaves around a recipe in its
 * recipes GUI, which is why the overhang is visible rather than clipped.</p>
 */
public final class LockedRecipeOverlay {

    /** How far outside the category's bounds the frame sits, on all four sides. */
    public static final int FRAME_MARGIN = 3;
    /** Frame band thickness, in pixels (drawn as nested 1px outlines). */
    private static final int FRAME_THICKNESS = 2;

    /**
     * §73.16b: 3/4 of the first pass's 11px. At this size the chip is a tab rather than a label, so
     * it carries no border stroke of its own - a 1px outline plus 8px-tall Japanese glyphs in an
     * 8px box would have the border eating the top and bottom row of every character.
     */
    private static final int BADGE_HEIGHT = 8;
    private static final int BADGE_PADDING = 3;
    /**
     * §73.16b: 0 = the chip sits <em>entirely</em> outside the frame, its bottom edge flush with the
     * frame's top line (user request 「完全に右上にはみ出るように」). The first pass let it overlap 5px
     * into the card so that a hypothetical clipping JEI would still show part of it; that trade is
     * dropped in favour of the requested look, and JEI 15.48 does not clip the layout.
     */
    private static final int BADGE_OVERLAP = 0;
    /** How far the chip overhangs the frame's right edge. */
    private static final int BADGE_RIGHT_OVERHANG = 2;

    /**
     * §81 (2026-10-31, レビュー「{@code draw} と {@code isHoveringBadge} が毎フレーム {@code translatable().getString()}
     * ＋ {@code font.width(...)} を実行する」): ラベル文字列とその幅をキャッシュし、言語リロードまで使い回す。
     * 無効化の鍵は {@link Language#getInstance()} の同一性: 言語切替え/リソースリロードのたびに新しい
     * {@code ClientLanguage} が {@code Language.inject} されるので、参照が変わったら張り直す（フォント幅の変化も
     * 同じリロード経路に乗る）。描画はクライアントスレッド専用なので非同期でよい。
     */
    private static Object cachedLanguage;
    private static String cachedLabel = "";
    private static int cachedLabelWidth;

    private static final int FRAME_COLOR = 0xFFE04B4B;
    private static final int BADGE_COLOR = 0xFF8E1F1F;
    private static final int BADGE_HOVER_COLOR = 0xFFC63A3A;
    private static final int BADGE_TEXT_COLOR = 0xFFFFFFFF;

    /**
     * Draws the frame and the chip for a recipe card of the given category size.
     *
     * @param hoveredBadge whether the cursor is over {@link #badgeRect} right now (the crafting
     *                     extension can hit-test; the brewing decorator has no input callbacks at
     *                     all and simply passes {@code false})
     */
    public static void draw(GuiGraphics graphics, int width, int height, boolean hoveredBadge) {
        int x0 = -FRAME_MARGIN;
        int y0 = -FRAME_MARGIN;
        int x1 = width + FRAME_MARGIN;
        int y1 = height + FRAME_MARGIN;
        for (int i = 0; i < FRAME_THICKNESS; i++) {
            graphics.renderOutline(x0 - i, y0 - i, (x1 - x0) + i * 2, (y1 - y0) + i * 2, FRAME_COLOR);
        }

        int[] badge = badgeRect(width);
        graphics.fill(badge[0], badge[1], badge[0] + badge[2], badge[1] + badge[3],
                hoveredBadge ? BADGE_HOVER_COLOR : BADGE_COLOR);
        graphics.drawString(Minecraft.getInstance().font, label(),
                badge[0] + BADGE_PADDING, badge[1], BADGE_TEXT_COLOR, false);
    }

    /** §81: ラベル文字列と幅を（言語が変わったときだけ）解決する。 */
    private static void ensureLabelCache() {
        Object language = Language.getInstance();
        if (language != cachedLanguage) {
            cachedLabel = Component.translatable("research_lib.jei.locked").getString();
            cachedLabelWidth = Minecraft.getInstance().font.width(cachedLabel);
            cachedLanguage = language;
        }
    }

    /**
     * {@code {x, y, w, h}} of the chip in category coordinates: sitting entirely above the frame's
     * top-right corner, its bottom edge flush with the frame's top line and overhanging it to the
     * right.
     */
    public static int[] badgeRect(int width) {
        ensureLabelCache();
        int badgeWidth = cachedLabelWidth + BADGE_PADDING * 2;
        int right = width + FRAME_MARGIN + BADGE_RIGHT_OVERHANG;
        int bottom = -FRAME_MARGIN + BADGE_OVERLAP;
        return new int[]{right - badgeWidth, bottom - BADGE_HEIGHT, badgeWidth, BADGE_HEIGHT};
    }

    public static boolean isHoveringBadge(int width, double mouseX, double mouseY) {
        int[] badge = badgeRect(width);
        return mouseX >= badge[0] && mouseX < badge[0] + badge[2]
                && mouseY >= badge[1] && mouseY < badge[1] + badge[3];
    }

    private static String label() {
        ensureLabelCache();
        return cachedLabel;
    }

    private LockedRecipeOverlay() {
    }
}
