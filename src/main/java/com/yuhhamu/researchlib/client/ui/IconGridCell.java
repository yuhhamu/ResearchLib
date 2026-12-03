package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Shared "icon grid cell" look (design doc §39): the exact square-cell rendering primitive used by
 * both {@code ResearchTreeScreen}'s "List of technologies" grid / queue cards
 * ({@code ResearchTreeScreen#drawGridCell}) and the research node editor's node-card list
 * ({@code ResearchNodeEditorScreen}), so the two screens draw literally the same pixels for "a node
 * as a small icon card" instead of two independently-maintained near-duplicates.
 *
 * <p>Deliberately reduced to primitive parameters (an icon {@link ItemStack}, a background color, a
 * list of border overlays, an optional bottom-right badge string, a dimmed flag) rather than
 * accepting either screen's own node record type directly, since the two screens' underlying data
 * models are unrelated: {@code ResearchTreeScreen} draws a server-synced {@code
 * TreeSyncPacket.NodeEntry} whose visual state (locked/reachable/selected/unlocked, cost-completion
 * badge) is driven by {@code ClientResearchProgress}, while the editor draws a purely local, unsynced
 * draft {@code JsonObject} with no progress concept at all - true field-for-field sharing of the two
 * screens' node types was not feasible, so each screen still owns deciding what these primitives
 * should be for its own node representation; only the actual pixel-drawing code is shared here.</p>
 *
 * <p><b>§81 - the cell's z-layer budget.</b> {@code GuiGraphics#renderItem} renders a real item
 * model at {@code z + 150} <em>with depth writes</em>, so anything flat drawn afterwards at a lower
 * z loses the depth test and disappears behind the icon. Every decoration therefore states its own
 * layer explicitly, and the three layers are chosen so that each nests inside the next:</p>
 * <ul>
 *   <li>{@code 0} - background fill, {@link #drawBorder} outlines, {@link #drawProgressRing}. None
 *       of these overlap the centred 16x16 icon's own pixels, so they need no lift.</li>
 *   <li>{@link #DECORATION_LAYER_Z} (200) - the decorations that deliberately sit <em>over</em> the
 *       icon: {@link #drawBottomStrip}, {@link #drawCornerBadges} and the bottom-right badge text.
 *       200 is above the icon's 150 and, crucially, far enough below
 *       {@code ResearchTreeScreen#TOOLTIP_LAYER_Z} (400) that the strip's own nested
 *       {@code renderItem} calls (200 + 150 = 350) still land under a tooltip. The pre-§81 value was
 *       400, which put those pack icons at 550 and punched them straight through the tooltip.</li>
 *   <li>{@link #DIMMED_LAYER_Z} (300) - the {@code dimmed} overlay, above every decoration AND above
 *       the strip's nested item renders, which is what makes this class's documented "a dimmed card
 *       fades as a whole" actually true. At z=0 it faded only the flat parts, so a search-dimmed card
 *       lost its frame and badges while its item icon stayed fully lit.</li>
 * </ul>
 */
public final class IconGridCell {

    public static final int SIZE = 32;

    /** §81: see the class javadoc's z-layer budget - decorations that must sit over the cell icon. */
    private static final int DECORATION_LAYER_Z = 200;
    /** §81: see the class javadoc's z-layer budget - the dimming overlay, above every decoration. */
    private static final int DIMMED_LAYER_Z = 300;

    public record Border(int color, int thickness) {
    }

    /**
     * §68 (F-5): one small top-right corner badge - a single-glyph marker for a structural
     * property of the node the card stands for (Factorio shows an infinity badge there for its
     * infinite/levelled technologies; this generalises that corner into a small, ordered badge
     * strip). Deliberately a dumb {glyph, colours} tuple: <em>which</em> badges a node earns and in
     * what priority order is the calling screen's decision (see {@code
     * ResearchTreeScreen#badgesFor}), so a new badge kind - e.g. F-7's planned "∞" for levelled
     * research - is one more entry in that list and needs no change here.
     */
    public record CornerBadge(String glyph, int textColor, int backgroundColor) {
    }

    /** §68: width/height of one {@link CornerBadge} chip, and the gap between two of them. */
    private static final int BADGE_BOX = 7;
    private static final int BADGE_GAP = 1;

    /**
     * Draws one square icon cell at {@code (x, y)} sized {@code size}x{@code size}: a solid
     * background fill, zero or more outline overlays (drawn in order, so a later entry draws over an
     * earlier one), a centered 16x16 item icon, an optional bottom-right badge string, and finally an
     * optional translucent "dimmed" overlay on top of everything.
     *
     * <p>Kept as the pre-§68 signature for callers that want none of the §68 card decorations
     * (the research node editor's card list draws local, unsynced drafts that have no progress or
     * trigger/lock concept at all) - it simply delegates with an empty badge list and no ring.</p>
     */
    public static void draw(GuiGraphics graphics, Font font, ItemStack icon, int x, int y, int size,
                             int backgroundColor, List<Border> borders, String badgeText, boolean dimmed) {
        draw(graphics, font, icon, x, y, size, backgroundColor, borders, badgeText, dimmed, List.of(), 0, 0);
    }

    /**
     * §68: the full cell draw - the pre-§68 look plus (F-5) a top-right strip of
     * {@link CornerBadge}s and (F-8) a partial "progress ring" traced along the cell's inner edge.
     * Both are drawn <em>under</em> the {@code dimmed} overlay so a dimmed card fades as a whole.
     *
     * @param cornerBadges badges to draw at the top-right, first entry closest to the corner
     *                     (highest priority); pass {@link List#of()} for none. The caller is
     *                     expected to have already capped the list to what fits.
     * @param progressRatio 0..1 retained-progress fraction for the ring; {@code <= 0} draws no ring
     * @param progressColor ARGB colour of the ring
     */
    public static void draw(GuiGraphics graphics, Font font, ItemStack icon, int x, int y, int size,
                             int backgroundColor, List<Border> borders, String badgeText, boolean dimmed,
                             List<CornerBadge> cornerBadges, double progressRatio, int progressColor) {
        draw(graphics, font, icon, x, y, size, backgroundColor, borders, badgeText, dimmed,
                cornerBadges, progressRatio, progressColor, null, List.of());
    }

    /**
     * §74 (2026-09-28): the §68 cell plus the bottom-left strip - the level number and the science
     * packs the node needs. See {@link #drawBottomStrip}.
     */
    public static void draw(GuiGraphics graphics, Font font, ItemStack icon, int x, int y, int size,
                             int backgroundColor, List<Border> borders, String badgeText, boolean dimmed,
                             List<CornerBadge> cornerBadges, double progressRatio, int progressColor,
                             String levelText, List<ItemStack> packIcons) {
        graphics.fill(x, y, x + size, y + size, backgroundColor);

        for (Border border : borders) {
            drawBorder(graphics, x, y, size, border.color(), border.thickness());
        }

        if (!icon.isEmpty()) {
            // §81: clamped at 0. The tree canvas draws its boxes at nodeSize() = NODE_SIZE * zoom,
            // which at the minimum zoom of 0.5 is 12px - a negative offset there pushed the fixed
            // 16x16 item icon 2px outside the cell on every side.
            int iconOffset = Math.max(0, (size - 16) / 2);
            graphics.renderItem(icon, x + iconOffset, y + iconOffset);
        }

        if (badgeText != null && !badgeText.isEmpty()) {
            // §81: lifted to the decoration layer with the rest of them - at z=0 this cost badge was
            // drawn under the cell's own icon, which is 16px of the 32px cell and overlaps the text.
            int badgeWidth = font.width(badgeText);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, DECORATION_LAYER_Z);
            graphics.drawString(font, badgeText, x + size - badgeWidth - 2, y + size - 9, 0xFFFFFFFF);
            graphics.pose().popPose();
        }

        drawCornerBadges(graphics, font, x, y, size, cornerBadges);
        drawBottomStrip(graphics, font, x, y, size, levelText, packIcons);
        drawProgressRing(graphics, x, y, size, progressRatio, progressColor);

        if (dimmed) {
            drawDimmedOverlay(graphics, x, y, size);
        }
    }

    /**
     * §81: the {@code dimmed} overlay, at {@link #DIMMED_LAYER_Z} so it covers the cell's item icon
     * (z=150) and the decoration layer's nested item renders (350) alike. Exposed because the tree
     * canvas draws its node boxes by hand and has to dim them identically - before §81 it had its own
     * inline {@code fill} at z=0, which is why a search-dimmed canvas node read as「枠だけ消えて
     * アイテムだけ明るく浮く」in-game.
     */
    public static void drawDimmedOverlay(GuiGraphics graphics, int x, int y, int size) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, DIMMED_LAYER_Z);
        graphics.fill(x, y, x + size, y + size, 0xB0000000);
        graphics.pose().popPose();
    }

    /**
     * §68 (F-5): the top-right badge strip, laid out right-to-left from the cell's top-right
     * corner so the highest-priority badge is always in the corner itself and adding a lower-priority
     * one never moves it. Exposed separately from {@link #draw} because the tree canvas draws its
     * node boxes by hand (scaled by zoom, so it can't go through this class's fixed-size cell path)
     * and still has to end up with pixel-identical badges.
     */
    public static void drawCornerBadges(GuiGraphics graphics, Font font, int x, int y, int size, List<CornerBadge> badges) {
        if (badges.isEmpty()) {
            return;
        }
        // §81: the whole strip runs inside the decoration pose. At z=0 these 7px chips were drawn
        // under the cell's own icon, so on a small (zoomed-out) canvas box the "∞" marker vanished
        // behind it - the mirror image of the §75 bug that lifted drawBottomStrip.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, DECORATION_LAYER_Z);
        try {
            int badgeX = x + size - BADGE_BOX;
            for (CornerBadge badge : badges) {
                if (badgeX < x) {
                    return;
                }
                graphics.fill(badgeX, y, badgeX + BADGE_BOX, y + BADGE_BOX, badge.backgroundColor());
                int glyphX = badgeX + Math.max(0, (BADGE_BOX - font.width(badge.glyph())) / 2);
                graphics.drawString(font, badge.glyph(), glyphX, y - 1, badge.textColor(), false);
                badgeX -= BADGE_BOX + BADGE_GAP;
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    /** §74: edge length of one pack icon in the bottom strip, as a fraction of the cell. A 32px
     * grid cell gets 8px icons, a 24px queue card 6px - small enough to read as a marker rather than
     * compete with the node's own centered icon, large enough that a science pack's colour is
     * unmistakable, which is the entire job of this strip. */
    private static int stripIconSize(int size) {
        return Math.max(6, size / 4);
    }

    /**
     * §74 (2026-09-28, ユーザー要望「カードとノードの左下に使用するパックをすべて表示するようにしてください」
     * と「右上の文字は無限のみ残してください」): the card's bottom-left strip - the level number
     * followed by every science pack the node requires, laid out left to right along the bottom
     * edge. This is where Factorio puts both, and between them they replace three of the four chips
     * §74 removed from the top-right corner (the finite level number and the "how many packs"
     * count), while showing strictly more: <em>which</em> packs, not how many.
     *
     * <p>Drawn over the cell's own icon rather than beside it because the cards are 24-32px and
     * there is no "beside". The level number gets a dark backing plate so it stays legible over a
     * bright item, and the strip stops - with a "+N" - rather than overflowing the cell when a node
     * needs more packs than fit.</p>
     *
     * <p>Exposed separately from {@link #draw} for the same reason {@link #drawCornerBadges} is: the
     * tree canvas draws its node boxes by hand at an arbitrary zoom and still has to produce exactly
     * these pixels.</p>
     */
    public static void drawBottomStrip(GuiGraphics graphics, Font font, int x, int y, int size,
                                       String levelText, List<ItemStack> packIcons) {
        if ((levelText == null || levelText.isEmpty()) && (packIcons == null || packIcons.isEmpty())) {
            return;
        }
        int iconSize = stripIconSize(size);
        int top = y + size - iconSize;
        int cursor = x + 1;
        int limit = x + size - 1;

        // §75 (実機FAIL「アイコンの裏に行っている」): GuiGraphics#renderItem pushes the cell's own
        // centred icon to z=150 and flushes it late, so a strip drawn afterwards at z=0 ended up
        // UNDER it. Everything below is therefore drawn inside one pose that sits well above that -
        // the nested renderItem calls add their own 150 on top of this, keeping the pack icons in
        // front of the node icon rather than behind it.
        // §81 (実機FAIL「アイテムアイコンがツールチップを貫通する」): 400 -> DECORATION_LAYER_Z (200).
        // 400 is ResearchTreeScreen#TOOLTIP_LAYER_Z itself, so the nested renderItem calls landed at
        // 400 + 150 = 550 and the pack icons drew straight through any tooltip over the card. 200
        // still clears the cell icon's 150, and 200 + 150 = 350 stays under the tooltip layer.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, DECORATION_LAYER_Z);
        try {
            drawBottomStripInner(graphics, font, x, y, size, levelText, packIcons, iconSize, top, cursor, limit);
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void drawBottomStripInner(GuiGraphics graphics, Font font, int x, int y, int size,
                                             String levelText, List<ItemStack> packIcons,
                                             int iconSize, int top, int cursor, int limit) {

        if (levelText != null && !levelText.isEmpty()) {
            int textWidth = font.width(levelText);
            graphics.fill(cursor - 1, top, Math.min(limit, cursor + textWidth + 1), y + size, 0xC0000000);
            graphics.drawString(font, levelText, cursor, y + size - 8, 0xFFFFFFFF, false);
            cursor += textWidth + 2;
        }
        if (packIcons == null || packIcons.isEmpty()) {
            return;
        }
        for (int i = 0; i < packIcons.size(); i++) {
            boolean last = i == packIcons.size() - 1;
            if (cursor + iconSize > limit) {
                // No room for this one: say how many are hidden instead of clipping silently.
                String more = "+" + (packIcons.size() - i);
                int moreWidth = font.width(more);
                graphics.fill(Math.max(x, limit - moreWidth - 1), top, limit, y + size, 0xC0000000);
                graphics.drawString(font, more, Math.max(x, limit - moreWidth), y + size - 8, 0xFFFFFFFF, false);
                return;
            }
            ItemStack stack = packIcons.get(i);
            if (!stack.isEmpty()) {
                graphics.pose().pushPose();
                graphics.pose().translate(cursor, top, 0);
                graphics.pose().scale(iconSize / 16f, iconSize / 16f, 1f);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popPose();
            }
            cursor += iconSize + (last ? 0 : 1);
        }
    }

    /**
     * §68 (F-8): a clockwise partial outline traced along the cell's <em>inner</em> 1px edge,
     * starting at the top-left corner - the card-sized stand-in for Factorio's per-technology
     * progress bar. Inset by design: every existing state/hover/search outline is drawn
     * <em>outside</em> the cell rect by {@link #drawBorder}, so the ring can never be mistaken for
     * one of those, nor overdraw them.
     *
     * <p>Shows retained progress, not just the node being researched right now - that is the whole
     * point (ResearchLib keeps per-node {@code scienceCycles} when the queue moves on, and until
     * now nothing in the UI said so).</p>
     */
    public static void drawProgressRing(GuiGraphics graphics, int x, int y, int size, double ratio, int color) {
        if (ratio <= 0 || size <= 2) {
            return;
        }
        int remaining = (int) Math.round(size * 4 * Math.min(1.0, ratio));
        if (remaining <= 0) {
            return;
        }
        int seg = Math.min(remaining, size);
        graphics.fill(x, y, x + seg, y + 1, color);
        remaining -= seg;
        if (remaining <= 0) {
            return;
        }
        seg = Math.min(remaining, size);
        graphics.fill(x + size - 1, y, x + size, y + seg, color);
        remaining -= seg;
        if (remaining <= 0) {
            return;
        }
        seg = Math.min(remaining, size);
        graphics.fill(x + size - seg, y + size - 1, x + size, y + size, color);
        remaining -= seg;
        if (remaining <= 0) {
            return;
        }
        seg = Math.min(remaining, size);
        graphics.fill(x, y + size - seg, x + 1, y + size, color);
    }

    /**
     * Shared 1px/2px outline helper (moved here verbatim from {@code ResearchTreeScreen#drawBorder},
     * which keeps its own private copy for the tree-canvas node box - a use this class deliberately
     * doesn't try to absorb, see class doc). Exposed {@code public} so a caller that needs a border
     * without a full {@link #draw} call (e.g. the editor's non-item "+ New node" card) can still
     * reuse this exact outline look.
     */
    public static void drawBorder(GuiGraphics graphics, int x, int y, int size, int color, int thickness) {
        graphics.fill(x - thickness, y - thickness, x + size + thickness, y, color);
        graphics.fill(x - thickness, y + size, x + size + thickness, y + size + thickness, color);
        graphics.fill(x - thickness, y - thickness, x, y + size + thickness, color);
        graphics.fill(x + size, y - thickness, x + size + thickness, y + size + thickness, color);
    }

    private IconGridCell() {
    }
}
