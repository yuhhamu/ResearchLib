package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.block.ResearchBenchMenu;
import com.yuuhamu.researchlib.network.CrankBenchPacket;
import com.yuuhamu.researchlib.network.NetworkHandler;
import com.yuuhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * The research bench GUI (design doc §6.12): a single slot and a "crank" button. Processing is now
 * automatic while the GUI is open (see {@code ResearchBenchBlockEntity#tickServer}) - the crank
 * button is repurposed as the hit-timing input for the periodic "crank timing challenge" QTE: every
 * few seconds a horizontal bar with a green hit zone appears ({@link ClientBenchQteState}, driven by
 * {@code StartBenchQtePacket}), and clicking the crank button while the moving indicator is inside
 * the hit zone grants a temporary 1.5x processing speed boost. Clicking while no QTE is active does
 * nothing server-side. No dedicated texture atlas exists yet, so the background is plain panels.
 */
public class ResearchBenchScreen extends AbstractContainerScreen<ResearchBenchMenu> {

    private static final int SLOT_SIZE = 18;
    private static final int QTE_BAR_X = 8;
    private static final int QTE_BAR_Y = 18;
    private static final int QTE_BAR_HEIGHT = 8;

    private Button crankButton;
    private int qteBarX;
    private int qteBarY;
    private int qteBarWidth;

    public ResearchBenchScreen(ResearchBenchMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        crankButton = addRenderableWidget(Button.builder(Component.translatable("gui.research_lib.crank"), b -> crank())
                .bounds(leftPos + 96, topPos + 28, 60, 20)
                .build());
    }

    private void crank() {
        NetworkHandler.CHANNEL.sendToServer(new CrankBenchPacket());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF8B8B8B);
        for (var slot : menu.slots) {
            if (slot.container == menu.blockEntity().slot()) {
                graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + SLOT_SIZE - 1, y + slot.y + SLOT_SIZE - 1, 0xFF373737);
            }
        }
        renderQteBar(graphics, partialTick);
    }

    private void renderQteBar(GuiGraphics graphics, float partialTick) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        if (!ClientBenchQteState.isActive(gameTime)) {
            return;
        }
        int barX = leftPos + QTE_BAR_X;
        int barY = topPos + QTE_BAR_Y;
        int barWidth = imageWidth - QTE_BAR_X * 2;
        qteBarX = barX;
        qteBarY = barY;
        qteBarWidth = barWidth;
        graphics.fill(barX, barY, barX + barWidth, barY + QTE_BAR_HEIGHT, 0xFF1E1E1E);
        int displayTicks = Math.max(1, ClientBenchQteState.displayTicks());
        int hitStartX = barX + Math.round(barWidth * (ClientBenchQteState.hitStartTick() / (float) displayTicks));
        int hitEndX = barX + Math.round(barWidth * (ClientBenchQteState.hitEndTick() / (float) displayTicks));
        graphics.fill(hitStartX, barY, hitEndX, barY + QTE_BAR_HEIGHT, 0xFF33CC33);
        float frac = ClientBenchQteState.progress(gameTime, partialTick);
        int indicatorX = barX + Math.round(barWidth * frac);
        graphics.fill(indicatorX - 1, barY - 2, indicatorX + 1, barY + QTE_BAR_HEIGHT + 2, 0xFFFFFFFF);
    }

    /** Draws a highlight outline around the crank button while a QTE window is active. */
    private void renderCrankHighlight(GuiGraphics graphics) {
        if (minecraft == null) {
            return;
        }
        if (minecraft.level == null) {
            return;
        }
        if (!ClientBenchQteState.isActive(minecraft.level.getGameTime())) {
            return;
        }
        int x = crankButton.getX() - 2;
        int y = crankButton.getY() - 2;
        int w = crankButton.getWidth() + 4;
        int h = crankButton.getHeight() + 4;
        int color = 0xFFFFFF33;
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y, x + 1, y + h, color);
        graphics.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** §6.12 QTE: hover hint over the timing bar while a window is active. */
    private void renderQteTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        if (!ClientBenchQteState.isActive(minecraft.level.getGameTime())) {
            return;
        }
        if (mouseX < qteBarX || mouseX >= qteBarX + qteBarWidth) {
            return;
        }
        if (mouseY < qteBarY || mouseY >= qteBarY + QTE_BAR_HEIGHT) {
            return;
        }
        graphics.renderTooltip(font, Component.translatable("research_lib.bench.qte_hint"), mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderCrankHighlight(graphics);
        renderQteTooltip(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, 0x404040, false);
        renderSelectedNodeProgress(graphics);
        graphics.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0x404040, false);
    }

    /** §6.12: plain text readout of the currently selected node progress, no power gauge. */
    private void renderSelectedNodeProgress(GuiGraphics graphics) {
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        if (selected == null) {
            graphics.drawString(font, Component.translatable("research_lib.bench.no_selection"), 8, 55, 0x707070, false);
            return;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(selected);
        if (node == null) {
            return;
        }
        if (node.cost().isEmpty()) {
            return;
        }
        int lineY = 55;
        graphics.drawString(font, Component.translatable(node.title()), 8, lineY, 0x404040, false);
        lineY += 10;
        for (TreeSyncPacket.CostEntry cost : node.cost()) {
            long have = ClientResearchProgress.getNodeCurrency(selected, cost.currency());
            TreeSyncPacket.CurrencyEntry currency = ClientResearchTreeData.currency(cost.currency());
            String currencyName = currency != null ? net.minecraft.client.resources.language.I18n.get(currency.displayName()) : cost.currency().toString();
            graphics.drawString(font, have + " / " + cost.amount() + " " + currencyName, 8, lineY, 0x404040, false);
            lineY += 10;
        }
    }
}
