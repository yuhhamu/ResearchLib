package com.yuuhamu.researchlib.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.yuuhamu.researchlib.block.ResearchLabMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The research lab GUI (design doc §6.7). No dedicated texture atlas exists yet, so the
 * background is drawn with plain panels via {@link GuiGraphics} rather than a custom PNG; slot
 * layout itself (dynamic grid sized to the loaded {@code research_conversion} count, scrollable
 * treatment left for a follow-up once slot counts are large in practice) matches
 * {@link ResearchLabMenu}.
 */
public class ResearchLabScreen extends AbstractContainerScreen<ResearchLabMenu> {

    private static final int SLOT_SIZE = 18;

    public ResearchLabScreen(ResearchLabMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = Math.max(166, 18 + ((menu.blockEntity().inputSlots().getSlots() + 8) / 9) * 18 + 96);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF8B8B8B);

        RenderSystem.enableBlend();
        for (var slot : menu.slots) {
            graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + SLOT_SIZE - 1, y + slot.y + SLOT_SIZE - 1, 0xFF373737);
        }
        RenderSystem.disableBlend();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, 0x404040, false);
        graphics.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0x404040, false);
    }
}
