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
 * The research bench GUI (design doc §6.12): a single slot, a "crank" button that sends one
 * {@link CrankBenchPacket} per click (the GUI-side stand-in for physically turning AE2's crank -
 * §6.12's 即時処理方式 confirmed decision), and a plain progress readout for whatever node is
 * currently selected (§6.4) - no power gauge, no module slots, matching the "primitive version"
 * decision. Like {@link ResearchLabScreen}, no dedicated texture atlas exists yet.
 */
public class ResearchBenchScreen extends AbstractContainerScreen<ResearchBenchMenu> {

    private static final int SLOT_SIZE = 18;

    public ResearchBenchScreen(ResearchBenchMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.research_lib.crank"), b -> crank())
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
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, 0x404040, false);
        renderSelectedNodeProgress(graphics);
        graphics.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0x404040, false);
    }

    /** §6.12: "単一スロット＋現在選択中ノードの進捗バーのみ" - a plain text readout, no power gauge. */
    private void renderSelectedNodeProgress(GuiGraphics graphics) {
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        if (selected == null) {
            graphics.drawString(font, Component.translatable("research_lib.bench.no_selection"), 8, 55, 0x707070, false);
            return;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(selected);
        if (node == null || node.cost().isEmpty()) {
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
