package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.gui.Font;

/**
 * §81 (2026-10-31, レビュー「truncate が 4 箇所に重複実装されている」): the one
 * ellipsis helper for every ResearchLib GUI.
 *
 * <p>§80 added the same seven lines to {@code ResearchBenchScreen}, {@code ResearchLabScreen} and
 * {@code ResearchHudOverlay}, and {@code ResearchLockStatusScreen} already had a fourth copy whose
 * guard was written differently - it clamped {@code maxWidth - font.width("...")} to 0 and therefore
 * returned a bare {@code "..."} for a row too narrow for anything, where the other three returned
 * {@code ""}. Four copies of a one-line rule is four chances for them to disagree about what a
 * too-narrow row looks like, so the rule lives here once and the screens call it.</p>
 */
public final class GuiText {

    /**
     * {@code text}, or its longest prefix that fits {@code maxWidth} px followed by {@code "..."}.
     *
     * @return {@code ""} when not even the ellipsis fits - a caller drawing that simply draws
     *         nothing, which is what a row narrower than three dots should look like.
     */
    public static String truncate(Font font, String text, int maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        int ellipsisWidth = font.width("...");
        if (maxWidth <= ellipsisWidth) {
            return "";
        }
        return font.plainSubstrByWidth(text, maxWidth - ellipsisWidth) + "...";
    }

    private GuiText() {
    }
}
