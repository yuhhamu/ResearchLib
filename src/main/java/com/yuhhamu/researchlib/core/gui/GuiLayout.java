package com.yuhhamu.researchlib.core.gui;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class GuiLayout {

    public record Grid(int x, int y, int perRow, int strideX, int strideY) {
        public int slotX(int i) {
            return x + (i % Math.max(1, perRow)) * strideX;
        }

        public int slotY(int i) {
            return y + (i / Math.max(1, perRow)) * strideY;
        }
    }

    public record Point(int x, int y) {
    }

    public record Rect(int x, int y, int w, int h) {
        public Rect at(int nx, int ny) {
            return new Rect(nx, ny, w, h);
        }
    }

    public static final GuiLayout EMPTY = new GuiLayout();

    @Nullable
    Integer width;
    @Nullable
    Integer height;
    @Nullable
    ResourceLocation background;
    int textureWidth = 256;
    int textureHeight = 256;
    @Nullable
    Grid packSlots;
    @Nullable
    Grid moduleSlots;
    @Nullable
    Point fuelSlot;
    @Nullable
    Point inventory;
    final Map<String, Rect> parts = new HashMap<>();
    final Map<String, Point> moves = new HashMap<>();
    final Map<String, Integer> colors = new HashMap<>();
    final Set<String> hidden = new HashSet<>();

    public int width(int def) {
        return width != null ? width : def;
    }

    public int height(int def) {
        return height != null ? height : def;
    }

    @Nullable
    public ResourceLocation background() {
        return background;
    }

    public int textureWidth() {
        return textureWidth;
    }

    public int textureHeight() {
        return textureHeight;
    }

    @Nullable
    public Grid packSlots() {
        return packSlots;
    }

    @Nullable
    public Grid moduleSlots() {
        return moduleSlots;
    }

    @Nullable
    public Point fuelSlot() {
        return fuelSlot;
    }

    @Nullable
    public Point inventory() {
        return inventory;
    }

    public Rect part(String name, Rect def) {
        Rect r = parts.get(name);
        if (r != null) {
            return r;
        }
        Point p = moves.get(name);
        return p != null ? def.at(p.x(), p.y()) : def;
    }

    public boolean shown(String name) {
        return !hidden.contains(name);
    }

    public int color(String name, int def) {
        return colors.getOrDefault(name, def);
    }

    public boolean hasColor(String name) {
        return colors.containsKey(name);
    }

    public boolean hasPartOverride(String name) {
        return parts.containsKey(name) || moves.containsKey(name);
    }

    public void size(int w, int h) {
        this.width = w;
        this.height = h;
    }

    public void background(ResourceLocation texture, int texW, int texH) {
        this.background = texture;
        this.textureWidth = texW;
        this.textureHeight = texH;
    }

    public void packSlots(Grid grid) {
        this.packSlots = grid;
    }

    public void moduleSlots(Grid grid) {
        this.moduleSlots = grid;
    }

    public void fuelSlot(int x, int y) {
        this.fuelSlot = new Point(x, y);
    }

    public void inventory(int x, int y) {
        this.inventory = new Point(x, y);
    }

    public void setPart(String name, Rect rect) {
        parts.put(name, rect);
        moves.remove(name);
        hidden.remove(name);
    }

    public void move(String name, int x, int y) {
        moves.put(name, new Point(x, y));
        parts.remove(name);
        hidden.remove(name);
    }

    public void setColor(String name, int argb) {
        colors.put(name, argb);
    }

    public void hide(String name) {
        hidden.add(name);
    }

    public void show(String name) {
        hidden.remove(name);
    }
}
