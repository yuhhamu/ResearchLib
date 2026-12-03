package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.core.pack.PackWear;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.IItemDecorator;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * §84: draws the durability bar of a partly-used science pack ({@link PackWear}), exactly where and
 * how vanilla draws a tool's - so it shows on the item in every inventory, not only in the lab.
 *
 * <p>Registered for every item, because a {@code research_conversion} may name any item and the
 * conversions are datapack content the client does not know at registration time. The check per
 * render is one NBT lookup and bails out immediately for everything without the tag.</p>
 */
public final class PackWearDecorator implements IItemDecorator {

    private static final PackWearDecorator INSTANCE = new PackWearDecorator();

    private PackWearDecorator() {
    }

    public static void register(RegisterItemDecorationsEvent event) {
        ForgeRegistries.ITEMS.getValues().forEach(item -> event.register(item, INSTANCE));
    }

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        if (!PackWear.has(stack) || stack.isBarVisible()) {
            // ResearchLib's own packs (SciencePackItem) answer isBarVisible themselves and vanilla
            // draws their bar; a real damage bar also already occupies the spot.
            return false;
        }
        float left = PackWear.topRemainingFraction(stack);
        int width = Math.round(13.0F * left);
        int color = Mth.hsvToRgb(left / 3.0F, 1.0F, 1.0F);
        int barX = x + 2;
        int barY = y + 13;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        // §85: the same two fills, render type and z as GuiGraphics#renderItemDecorations.
        graphics.fill(RenderType.guiOverlay(), barX, barY, barX + 13, barY + 2, 0xFF000000);
        graphics.fill(RenderType.guiOverlay(), barX, barY, barX + width, barY + 1, color | 0xFF000000);
        graphics.pose().popPose();
        return false;
    }
}
