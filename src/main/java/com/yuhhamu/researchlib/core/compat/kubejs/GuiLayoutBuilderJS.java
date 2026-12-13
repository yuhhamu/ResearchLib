package com.yuhhamu.researchlib.core.compat.kubejs;

import com.yuhhamu.researchlib.core.gui.GuiLayout;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;

@Info("Layout of a research lab / bench GUI. Positions are pixels from the window's top-left corner.")
public class GuiLayoutBuilderJS extends EventJS {

    private final GuiLayout layout;

    public GuiLayoutBuilderJS(GuiLayout layout) {
        this.layout = layout;
    }

    @Info("Window size in pixels.")
    public GuiLayoutBuilderJS size(int width, int height) {
        layout.size(width, height);
        return this;
    }

    @Info("Background image (e.g. 'mypack:textures/gui/lab.png', a 256x256 file). Replaces the plain grey panel.")
    public GuiLayoutBuilderJS background(String texture) {
        return background(texture, 256, 256);
    }

    @Info("Background image and the size of the image file.")
    public GuiLayoutBuilderJS background(String texture, int textureWidth, int textureHeight) {
        layout.background(new ResourceLocation(texture), textureWidth, textureHeight);
        return this;
    }

    @Info("Science pack slots: top-left corner and slots per row (18px apart, rows 21px apart).")
    public GuiLayoutBuilderJS packSlots(int x, int y, int perRow) {
        return packSlots(x, y, perRow, 18, 21);
    }

    @Info("Science pack slots: top-left corner, slots per row and the distance between slots and rows.")
    public GuiLayoutBuilderJS packSlots(int x, int y, int perRow, int strideX, int strideY) {
        layout.packSlots(new GuiLayout.Grid(x, y, perRow, strideX, strideY));
        return this;
    }

    @Info("Module slots (labs): top-left corner and slots per row.")
    public GuiLayoutBuilderJS moduleSlots(int x, int y, int perRow) {
        layout.moduleSlots(new GuiLayout.Grid(x, y, perRow, 18, 18));
        return this;
    }

    @Info("Redstone fuel slot (labs).")
    public GuiLayoutBuilderJS fuelSlot(int x, int y) {
        layout.fuelSlot(x, y);
        return this;
    }

    @Info("Top-left corner of the player inventory (the hotbar is 58px below).")
    public GuiLayoutBuilderJS inventory(int x, int y) {
        layout.inventory(x, y);
        return this;
    }

    @Info("Moves a part and sets its size. Parts: title, help, card, no_selection, research_title, research_bar, productivity_bar, energy_bar, fuel_bar (labs); progress_bar, qte_bar, qte_button (benches).")
    public GuiLayoutBuilderJS part(String name, int x, int y, int width, int height) {
        layout.setPart(name, new GuiLayout.Rect(x, y, width, height));
        return this;
    }

    @Info("Moves a part, keeping its size.")
    public GuiLayoutBuilderJS move(String name, int x, int y) {
        layout.move(name, x, y);
        return this;
    }

    @Info("Moves a text part (title, research_title, no_selection) and sets its colour (0xRRGGBB).")
    public GuiLayoutBuilderJS label(String name, int x, int y, long color) {
        layout.move(name, x, y);
        layout.setColor(name, (int) color);
        return this;
    }

    @Info("Colour of a part (0xAARRGGBB, or 0xRRGGBB for text). Also: panel, bar_background.")
    public GuiLayoutBuilderJS color(String name, long argb) {
        layout.setColor(name, (int) argb);
        return this;
    }

    @Info("Hides parts. Also: panel, slot_backgrounds, pack_ghosts, pack_outlines, pack_dimming, tool_ghosts, research_percent, progress_percent, qte_status, unsupported_band.")
    public GuiLayoutBuilderJS hide(String... names) {
        for (String name : names) {
            layout.hide(name);
        }
        return this;
    }

    @Info("Shows a part hidden earlier.")
    public GuiLayoutBuilderJS show(String name) {
        layout.show(name);
        return this;
    }
}
