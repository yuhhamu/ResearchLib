package com.yuuhamu.researchlib.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.yuuhamu.researchlib.block.ResearchLabMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The research lab GUI (design doc ﾂｧ6.7). No dedicated texture atlas exists yet, so the
 * background is drawn with plain panels via {@link GuiGraphics} rather than a custom PNG; slot
 * layout itself (dynamic grid sized to the loaded {@code research_conversion} count, scrollable
 * treatment left for a follow-up once slot counts are large in practice) matches
 * {@link ResearchLabMenu}.
 */
public class ResearchLabScreen extends AbstractContainerScreen<ResearchLabMenu> {

    private static final int SLOT_SIZE = 18;

    private int energyBarX;
    private int energyBarY;
    private int energyBarWidth;
    private int energyBarHeight;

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

        renderEnergyBar(graphics, x, y);
        renderFuelProgress(graphics, x, y);
    }

    private void renderEnergyBar(GuiGraphics graphics, int x, int y) {
        var fuelSlot = menu.slots.get(menu.fuelSlotIndex());
        int barX = x + fuelSlot.x + SLOT_SIZE + 6;
        int barY = y + fuelSlot.y - 1;
        int barWidth = 6;
        int barHeight = SLOT_SIZE;
        this.energyBarX = barX;
        this.energyBarY = barY;
        this.energyBarWidth = barWidth;
        this.energyBarHeight = barHeight;
        int stored = menu.blockEntity().clientEnergyStored();
        int capacity = Math.max(1, menu.blockEntity().clientEnergyCapacity());
        int filled = Math.round(barHeight * (stored / (float) capacity));
        graphics.fill(barX, barY, barX + barWidth, barY + barHeight, 0xFF1E1E1E);
        graphics.fill(barX + 1, barY + barHeight - filled + 1, barX + barWidth - 1, barY + barHeight - 1, 0xFFE04030);
    }

    private void renderFuelProgress(GuiGraphics graphics, int x, int y) {
        var fuelSlot = menu.slots.get(menu.fuelSlotIndex());
        int total = Math.max(1, menu.blockEntity().fuelBurnTicksTotal());
        int remaining = menu.blockEntity().fuelBurnTicksRemaining();
        int height = SLOT_SIZE;
        int filled = Math.round(height * (remaining / (float) total));
        int barX = x + fuelSlot.x - 5;
        int barY = y + fuelSlot.y - 1;
        graphics.fill(barX, barY, barX + 3, barY + height, 0xFF1E1E1E);
        graphics.fill(barX, barY + height - filled, barX + 3, barY + height, 0xFFFF8800);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (mouseX >= energyBarX) {
            if (mouseX < energyBarX + energyBarWidth) {
                if (mouseY >= energyBarY) {
                    if (mouseY < energyBarY + energyBarHeight) {
                        int stored = menu.blockEntity().clientEnergyStored();
                        int capacity = menu.blockEntity().clientEnergyCapacity();
                        graphics.renderTooltip(font, Component.translatable("gui.research_lib.energy_tooltip", stored, capacity), mouseX, mouseY);
                    }
                }
            }
        }
        var hoveredFuelSlot = menu.slots.get(menu.fuelSlotIndex());
        if (hoveredFuelSlot.getItem().isEmpty()) {
            int fx;
            int fy;
            fx = leftPos + hoveredFuelSlot.x;
            fy = topPos + hoveredFuelSlot.y;
            if (mouseX >= fx) {
                if (mouseX < fx + SLOT_SIZE) {
                    if (mouseY >= fy) {
                        if (mouseY < fy + SLOT_SIZE) {
                            graphics.renderTooltip(font, Component.translatable("gui.research_lib.redstone_fuel"), mouseX, mouseY);
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, 0x404040, false);
        graphics.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0x404040, false);
    }
}
