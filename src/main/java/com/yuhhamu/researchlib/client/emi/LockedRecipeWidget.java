package com.yuhhamu.researchlib.client.emi;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.client.jei.LockedRecipeOverlay;
import com.yuhhamu.researchlib.client.jei.ResearchTreeFocusLink;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * The frame and "locked" chip around a locked EMI recipe. The chip explains which research unlocks the
 * recipe and opens it on click. {@link LockedRecipeOverlay} and {@link ResearchTreeFocusLink} are
 * shared with the JEI integration and use no JEI classes.
 */
final class LockedRecipeWidget extends Widget {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final RecipeLockTarget target;
    private final int width;
    private final int height;

    LockedRecipeWidget(RecipeLockTarget target, int width, int height) {
        this.target = target;
        this.width = width;
        this.height = height;
    }

    @Override
    public Bounds getBounds() {
        if (!target.isLocked()) {
            return Bounds.EMPTY;
        }
        int[] badge = LockedRecipeOverlay.badgeRect(width);
        return new Bounds(badge[0], badge[1], badge[2], badge[3]);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (target.isLocked()) {
            LockedRecipeOverlay.draw(graphics, width, height,
                    LockedRecipeOverlay.isHoveringBadge(width, mouseX, mouseY));
        }
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        if (!target.isLocked()) {
            return List.of();
        }
        List<ClientTooltipComponent> lines = new ArrayList<>(3);
        lines.add(line(Component.translatable("research_lib.jei.locked.tooltip").withStyle(ChatFormatting.RED)));
        String nodeTitle = target.blockingNodeTitle();
        if (nodeTitle != null) {
            lines.add(line(Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                    .withStyle(ChatFormatting.YELLOW)));
        }
        lines.add(line(Component.translatable("research_lib.jei.go_to_research").withStyle(ChatFormatting.GRAY)));
        return lines;
    }

    private static ClientTooltipComponent line(Component text) {
        return EmiTooltipComponents.of(text);
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !target.isLocked() || !LockedRecipeOverlay.isHoveringBadge(width, mouseX, mouseY)) {
            return false;
        }
        ResourceLocation nodeId = target.blockingNode();
        LOGGER.debug("research_lib: EMI lock chip clicked for {}, node {}", target, nodeId);
        ResearchTreeFocusLink.openForNode(nodeId);
        return true;
    }
}
