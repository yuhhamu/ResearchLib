package com.yuhhamu.researchlib.client.gui;

import com.yuhhamu.researchlib.core.gui.GuiLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

public final class MachineGuiContext {

    public final ResourceLocation blockId;
    public final String machine;
    public final GuiLayout layout;
    public GuiGraphics graphics;
    public String phase = "background";
    public int left;
    public int top;
    public int width;
    public int height;
    public int mouseX;
    public int mouseY;
    public float partialTick;
    public double progress;
    public double cycle;
    public double productivity;
    public boolean hasProductivity;
    public int energy;
    public int energyCapacity;
    public double fuel;
    @Nullable
    public ResourceLocation node;
    @Nullable
    public Component nodeTitle;
    public int level;
    public boolean active;
    public boolean boosting;
    public boolean qte;
    public boolean runnable = true;
    private final Set<String> cancelled = new HashSet<>();

    public MachineGuiContext(ResourceLocation blockId, String machine, GuiLayout layout) {
        this.blockId = blockId;
        this.machine = machine;
        this.layout = layout;
    }

    public void beginFrame(GuiGraphics graphics, int left, int top, int width, int height, int mouseX, int mouseY, float partialTick) {
        this.graphics = graphics;
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.partialTick = partialTick;
        this.cancelled.clear();
    }

    public void cancel(String part) {
        cancelled.add(part);
    }

    public boolean drawn(String part) {
        return layout.shown(part) && !cancelled.contains(part);
    }

    public GuiLayout.Rect part(String name, int x, int y, int w, int h) {
        return layout.part(name, new GuiLayout.Rect(x, y, w, h));
    }

    public int color(String name, int def) {
        return layout.color(name, def);
    }
}
