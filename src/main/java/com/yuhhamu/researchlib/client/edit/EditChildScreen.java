package com.yuhhamu.researchlib.client.edit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * §82: base class of every popup the tree editor opens on top of {@code ResearchTreeScreen}. It exists so
 * {@code ClientEditorData} can tell "an editor popup is open, do not replace it with a fresh tree
 * screen when the next sync arrives" from "no editor UI is open", and so every popup closes back to
 * its parent the same way.
 */
public abstract class EditChildScreen extends Screen {

    protected final Screen parent;

    protected EditChildScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    /**
     * Draws the dim backdrop every popup sits on. The tree screen underneath is deliberately NOT
     * re-rendered: its item icons are drawn at a higher z than a flat fill, so they (and its text)
     * showed straight through the veil and cluttered the popup.
     */
    protected void renderVeil(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(0, 0, width, height, 0xC0000000);
    }

    protected void closeToParent() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void onClose() {
        closeToParent();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
