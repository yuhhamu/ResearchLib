package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * §88 (2026-12-03, ユーザー要望「ボタンを背景になじませてください」): a flat button for the dark editor
 * popups. Vanilla's stone-grey bevelled button stood out against the #2B2B2B panels; this one is a
 * slightly lighter flat fill with a 1px outline that brightens on hover, and greys out when inactive.
 */
public class FlatButton extends Button {

    private static final int BG = 0xFF383838;
    private static final int BG_HOVER = 0xFF474747;
    private static final int BG_INACTIVE = 0xFF2F2F2F;
    private static final int EDGE = 0xFF505050;
    private static final int EDGE_HOVER = 0xFFA0A0A0;
    private static final int TEXT = 0xFFE8E8E8;
    private static final int TEXT_INACTIVE = 0xFF6E6E6E;

    public FlatButton(int x, int y, int width, int height, Component message, Runnable action) {
        super(x, y, width, height, message, b -> action.run(), DEFAULT_NARRATION);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hot = active && isHoveredOrFocused();
        graphics.fill(x, y, x + w, y + h, hot ? EDGE_HOVER : EDGE);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, !active ? BG_INACTIVE : hot ? BG_HOVER : BG);
        Font font = Minecraft.getInstance().font;
        String text = GuiText.truncate(font, getMessage().getString(), w - 6);
        graphics.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2 + 1,
                active ? TEXT : TEXT_INACTIVE, false);
    }
}
