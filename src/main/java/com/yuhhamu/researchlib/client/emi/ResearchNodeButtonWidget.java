package com.yuhhamu.researchlib.client.emi;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.client.jei.ResearchTreeFocusLink;
import com.yuhhamu.researchlib.registry.ModItems;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.screen.WidgetGroup;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * The EMI counterpart of JEI's research node button: shown in the recipe's button column while the
 * recipe is locked, and opens the unlocking research node. EMI adds its own buttons after the
 * decorators run, so the free spot above them is looked up on each use.
 */
final class ResearchNodeButtonWidget extends Widget {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int SIZE = 12;
    private static final int STEP = 14;
    private static final int GAP = 5;
    private static final int TOP_LIMIT = -4;

    private final RecipeLockTarget target;
    private final WidgetHolder holder;
    private ItemStack icon;

    ResearchNodeButtonWidget(RecipeLockTarget target, WidgetHolder holder) {
        this.target = target;
        this.holder = holder;
    }

    @Override
    public Bounds getBounds() {
        if (!target.isLocked()) {
            return Bounds.EMPTY;
        }
        int x = holder.getWidth() + GAP;
        int y = holder.getHeight() - SIZE;
        if (holder instanceof WidgetGroup group) {
            boolean occupied = false;
            int top = 0;
            for (Widget widget : group.widgets) {
                if (widget == this || widget instanceof LockedRecipeWidget) {
                    continue;
                }
                Bounds other = widget.getBounds();
                if (other.x() == x && other.width() == SIZE && other.height() == SIZE) {
                    top = occupied ? Math.min(top, other.y()) : other.y();
                    occupied = true;
                }
            }
            if (occupied) {
                y = top - STEP;
                // No room left in the column: start a second one at the bottom.
                if (y < TOP_LIMIT) {
                    x += STEP;
                    y = holder.getHeight() - SIZE;
                }
            }
        }
        return new Bounds(x, y, SIZE, SIZE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!target.isLocked()) {
            return;
        }
        Bounds bounds = getBounds();
        int x = bounds.x();
        int y = bounds.y();
        graphics.fill(x, y, x + SIZE, y + SIZE, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1,
                bounds.contains(mouseX, mouseY) ? 0xFF9AA5C8 : 0xFF8B8B8B);
        if (icon == null) {
            icon = new ItemStack(ModItems.PRIMITIVE_SCIENCE_PACK.get());
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x + 1, y + 1, 0);
        float scale = (SIZE - 2) / 16.0F;
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.renderItem(icon, 0, 0);
        graphics.pose().popPose();
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        if (!target.isLocked()) {
            return List.of();
        }
        List<ClientTooltipComponent> lines = new ArrayList<>(2);
        lines.add(EmiTooltipComponents.of(Component.translatable("research_lib.jei.show_node")));
        String nodeTitle = target.blockingNodeTitle();
        if (nodeTitle != null) {
            lines.add(EmiTooltipComponents.of(
                    Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                            .withStyle(ChatFormatting.YELLOW)));
        }
        return lines;
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !target.isLocked() || !getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        ResourceLocation nodeId = target.blockingNode();
        if (nodeId == null) {
            return false;
        }
        LOGGER.debug("research_lib: EMI research button clicked for {}, node {}", target, nodeId);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        ResearchTreeFocusLink.openForNode(nodeId);
        return true;
    }
}
