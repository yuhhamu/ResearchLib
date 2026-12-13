package com.yuhhamu.researchlib.core.compat.kubejs;

import com.yuhhamu.researchlib.client.gui.MachineGuiContext;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

@Info("A research lab / bench GUI being drawn. Positions are pixels from the window's top-left corner.")
public class MachineGuiEventJS extends EventJS {

    private final MachineGuiContext ctx;
    @Nullable
    private final List<Component> lines;

    public MachineGuiEventJS(MachineGuiContext ctx, @Nullable List<Component> lines) {
        this.ctx = ctx;
        this.lines = lines;
    }

    @Info("The machine's block id.")
    public String getBlock() {
        return ctx.blockId.toString();
    }

    @Info("'lab' or 'bench'.")
    public String getMachine() {
        return ctx.machine;
    }

    @Info("'background' (before the built-in parts are drawn) or 'foreground' (after everything, above the items).")
    public String getPhase() {
        return ctx.phase;
    }

    public boolean isBackground() {
        return "background".equals(ctx.phase);
    }

    public boolean isForeground() {
        return "foreground".equals(ctx.phase);
    }

    @Info("Vanilla GuiGraphics, in screen coordinates (add left/top).")
    public GuiGraphics getGraphics() {
        return ctx.graphics;
    }

    public int getLeft() {
        return ctx.left;
    }

    public int getTop() {
        return ctx.top;
    }

    public int getWidth() {
        return ctx.width;
    }

    public int getHeight() {
        return ctx.height;
    }

    @Info("Mouse position relative to the window.")
    public int getMouseX() {
        return ctx.mouseX - ctx.left;
    }

    @Info("Mouse position relative to the window.")
    public int getMouseY() {
        return ctx.mouseY - ctx.top;
    }

    public float getPartialTick() {
        return ctx.partialTick;
    }

    @Info("Progress of the current research, 0..1.")
    public double getProgress() {
        return ctx.progress;
    }

    @Info("Wear of the pack being used up, 0..1.")
    public double getCycle() {
        return ctx.cycle;
    }

    @Info("Productivity bank, 0..1 (labs).")
    public double getProductivity() {
        return ctx.productivity;
    }

    public boolean getHasProductivity() {
        return ctx.hasProductivity;
    }

    @Info("Stored FE (labs).")
    public int getEnergy() {
        return ctx.energy;
    }

    @Info("FE capacity (labs).")
    public int getEnergyCapacity() {
        return ctx.energyCapacity;
    }

    @Info("Redstone fuel left in the current dust, 0..1 (labs).")
    public double getFuel() {
        return ctx.fuel;
    }

    @Info("Id of the research being worked on, or null.")
    @Nullable
    public String getNode() {
        return ctx.node == null ? null : ctx.node.toString();
    }

    @Nullable
    public Component getNodeTitle() {
        return ctx.nodeTitle;
    }

    @Info("Level of the research being worked on (levelled research).")
    public int getLevel() {
        return ctx.level;
    }

    @Info("True while the machine is researching.")
    public boolean getActive() {
        return ctx.active;
    }

    @Info("True while the bench's timing bonus is active (benches).")
    public boolean getBoosting() {
        return ctx.boosting;
    }

    @Info("True while a timing challenge is on screen (benches).")
    public boolean getQte() {
        return ctx.qte;
    }

    @Info("False when this bench does not accept every pack the research needs.")
    public boolean getRunnable() {
        return ctx.runnable;
    }

    @Info("Stops a built-in part from being drawn this frame (call in the background phase).")
    public void cancel(String part) {
        ctx.cancel(part);
    }

    @Info("True if the mouse is over the rectangle (window coordinates).")
    public boolean isHovering(int x, int y, int width, int height) {
        int mx = getMouseX();
        int my = getMouseY();
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    @Info("Fills a rectangle (window coordinates, colour 0xAARRGGBB).")
    public void fill(int x, int y, int width, int height, long argb) {
        ctx.graphics.fill(ctx.left + x, ctx.top + y, ctx.left + x + width, ctx.top + y + height, (int) argb);
    }

    @Info("Draws text (window coordinates, colour 0xRRGGBB).")
    public void text(Component text, int x, int y, long color) {
        text(text, x, y, color, false);
    }

    @Info("Draws text with or without a shadow.")
    public void text(Component text, int x, int y, long color, boolean shadow) {
        ctx.graphics.drawString(Minecraft.getInstance().font, text, ctx.left + x, ctx.top + y, (int) color, shadow);
    }

    @Info("Draws part of an image (window coordinates). The image file is textureWidth x textureHeight.")
    public void blit(ResourceLocation texture, int x, int y, int width, int height, int u, int v, int textureWidth, int textureHeight) {
        ctx.graphics.blit(texture, ctx.left + x, ctx.top + y, u, v, width, height, textureWidth, textureHeight);
    }

    @Info("Draws a whole image stretched to width x height (window coordinates).")
    public void blit(ResourceLocation texture, int x, int y, int width, int height) {
        ctx.graphics.blit(texture, ctx.left + x, ctx.top + y, 0, 0, width, height, width, height);
    }

    @Info("Draws an item (window coordinates).")
    public void item(ItemStack stack, int x, int y) {
        ctx.graphics.renderItem(stack, ctx.left + x, ctx.top + y);
    }

    @Info("Adds a tooltip line (guiTooltip only). Any line replaces the built-in hover text.")
    public void add(Component line) {
        if (lines != null) {
            lines.add(line);
        }
    }
}
