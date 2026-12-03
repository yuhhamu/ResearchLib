package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** §92: a 16x16 {@link FlatButton} with a pixel eyedropper (pipette) instead of text - "pick it on screen". */
public class EyedropperButton extends FlatButton {

    public EyedropperButton(int x, int y, Component tooltip, Runnable action) {
        super(x, y, 16, 16, Component.empty(), action);
        setTooltip(Tooltip.create(tooltip));
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        int x = getX();
        int y = getY();
        int glass = active ? 0xFFE8E8E8 : 0xFF707070;
        int bulb = active ? 0xFF6FA8DC : 0xFF505050;
        // rubber bulb (top right)
        graphics.fill(x + 10, y + 2, x + 14, y + 6, bulb);
        // collar
        graphics.fill(x + 9, y + 5, x + 11, y + 7, 0xFF9A9A9A);
        // glass tube running down-left
        for (int i = 0; i < 5; i++) {
            graphics.fill(x + 8 - i, y + 6 + i, x + 10 - i, y + 8 + i, glass);
        }
        // tip
        graphics.fill(x + 3, y + 11, x + 4, y + 13, glass);
    }
}
