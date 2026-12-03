package com.yuhhamu.researchlib.client.edit;

import com.yuhhamu.researchlib.client.ui.GuiText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.yuhhamu.researchlib.client.ui.FlatButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * §82: the one search-and-pick list the tree editor uses for every "choose from a registry" field -
 * node icon, category, prerequisites, science packs, element-lock items/blocks and recipe locks.
 *
 * <p>FTB Quests opens a dedicated chooser for each such config value; building six separate screens
 * for what is one interaction (filter a list, click rows) would have been six times the code, so this
 * is parameterised instead. {@code multi} switches between "click a row to take it" and "click rows to
 * toggle them, then press OK".</p>
 *
 * <p>Rows draw their item icon lazily - a registry-wide item list is thousands of entries, but only
 * the handful on screen ever build an {@link ItemStack}, and each is cached after the first frame.</p>
 */
public final class ListPickerScreen extends EditChildScreen {

    /** One selectable row. {@code iconSupplier} may be null (a plain text row). */
    public record Entry(String id, String label, Supplier<ItemStack> iconSupplier) {
    }

    private static final int PANEL_WIDTH = 300;
    private static final int ROW_HEIGHT = 20;
    private static final int ICON_SIZE = 16;
    private static final int HEADER_HEIGHT = 40;
    private static final int FOOTER_HEIGHT = 30;

    private final List<Entry> entries;
    private final boolean multi;
    private final boolean allowCustom;
    private final Set<String> selected = new LinkedHashSet<>();
    private final Consumer<List<String>> onDone;
    private final Map<String, ItemStack> iconCache = new HashMap<>();

    private EditBox searchBox;
    private List<Entry> filtered;
    private String lastQuery = null;
    private double scroll;

    private int panelX;
    private int panelY;
    private int panelHeight;

    public ListPickerScreen(Component title, Screen parent, List<Entry> entries, boolean multi,
                            List<String> initiallySelected, Consumer<List<String>> onDone) {
        this(title, parent, entries, multi, initiallySelected, onDone, false);
    }

    /**
     * @param allowCustom §88: when the search text is a valid id that is not in the list, offer it as
     *                    an extra first row - for ids the client cannot list (a KubeJS action id).
     */
    public ListPickerScreen(Component title, Screen parent, List<Entry> entries, boolean multi,
                            List<String> initiallySelected, Consumer<List<String>> onDone, boolean allowCustom) {
        super(title, parent);
        this.allowCustom = allowCustom;
        this.entries = entries;
        this.multi = multi;
        this.selected.addAll(initiallySelected);
        this.onDone = onDone;
        this.filtered = entries;
    }

    @Override
    protected void init() {
        super.init();
        panelHeight = Math.min(height - 20, 260);
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - panelHeight) / 2;

        String previous = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, panelX + 8, panelY + 20, PANEL_WIDTH - 16, 14,
                Component.translatable("gui.research_lib.edit.search"));
        searchBox.setHint(Component.translatable("gui.research_lib.edit.search"));
        searchBox.setMaxLength(64);
        searchBox.setValue(previous);
        addRenderableWidget(searchBox);
        setInitialFocus(searchBox);

        int buttonY = panelY + panelHeight - 24;
        if (multi) {
            addRenderableWidget(new FlatButton(panelX + PANEL_WIDTH - 8 - 130, buttonY, 62, 18, Component.translatable("gui.research_lib.edit.ok"), () -> finish()));
            addRenderableWidget(new FlatButton(panelX + PANEL_WIDTH - 8 - 64, buttonY, 62, 18, Component.translatable("gui.research_lib.edit.cancel"), () -> closeToParent()));
        } else {
            addRenderableWidget(new FlatButton(panelX + PANEL_WIDTH - 8 - 64, buttonY, 62, 18, Component.translatable("gui.research_lib.edit.cancel"), () -> closeToParent()));
        }
    }

    private void finish() {
        // Run the callback first, then restore the parent: the callback may itself open a screen.
        Screen before = Minecraft.getInstance().screen;
        onDone.accept(new ArrayList<>(selected));
        if (Minecraft.getInstance().screen == before) {
            closeToParent();
        }
    }

    private int listTop() {
        return panelY + HEADER_HEIGHT;
    }

    private int listBottom() {
        return panelY + panelHeight - FOOTER_HEIGHT;
    }

    private void refilter() {
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.equals(lastQuery)) {
            return;
        }
        lastQuery = query;
        scroll = 0;
        if (query.isEmpty()) {
            filtered = entries;
            return;
        }
        List<Entry> out = new ArrayList<>();
        boolean exact = false;
        for (Entry e : entries) {
            if (e.label().toLowerCase(Locale.ROOT).contains(query) || e.id().toLowerCase(Locale.ROOT).contains(query)) {
                out.add(e);
            }
            exact |= e.id().equals(query) || e.id().equals("research_lib:" + query);
        }
        if (allowCustom && !exact) {
            String id = query.contains(":") ? query : "research_lib:" + query;
            if (net.minecraft.resources.ResourceLocation.isValidResourceLocation(id)) {
                out.add(0, new Entry(id, Component.translatable("gui.research_lib.edit.custom_id", id).getString(), null));
            }
        }
        filtered = out;
    }

    private double maxScroll() {
        return Math.max(0, filtered.size() * ROW_HEIGHT - (listBottom() - listTop()));
    }

    private ItemStack iconOf(Entry entry) {
        if (entry.iconSupplier() == null) {
            return ItemStack.EMPTY;
        }
        return iconCache.computeIfAbsent(entry.id(), k -> {
            try {
                ItemStack stack = entry.iconSupplier().get();
                return stack == null ? ItemStack.EMPTY : stack;
            } catch (RuntimeException e) {
                return ItemStack.EMPTY;
            }
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderVeil(graphics, mouseX, mouseY, partialTick);
        refilter();
        scroll = Math.max(0, Math.min(scroll, maxScroll()));

        graphics.fill(panelX - 1, panelY - 1, panelX + PANEL_WIDTH + 1, panelY + panelHeight + 1, 0xFF000000);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + panelHeight, 0xFF2B2B2B);
        graphics.drawString(font, getTitle(), panelX + 8, panelY + 6, 0xFFFFFFFF, false);
        String count = filtered.size() + (multi ? " / " + selected.size() : "");
        graphics.drawString(font, count, panelX + PANEL_WIDTH - 8 - font.width(count), panelY + 6, 0xFF9A9A9A, false);

        int top = listTop();
        int bottom = listBottom();
        graphics.fill(panelX + 6, top, panelX + PANEL_WIDTH - 6, bottom, 0xFF1A1A1A);
        graphics.enableScissor(panelX + 6, top, panelX + PANEL_WIDTH - 6, bottom);
        int first = (int) (scroll / ROW_HEIGHT);
        int last = Math.min(filtered.size(), first + (bottom - top) / ROW_HEIGHT + 2);
        int textWidth = PANEL_WIDTH - 16 - ICON_SIZE - 28;
        for (int i = first; i < last; i++) {
            Entry entry = filtered.get(i);
            int rowY = top + i * ROW_HEIGHT - (int) scroll;
            boolean hovering = mouseX >= panelX + 6 && mouseX < panelX + PANEL_WIDTH - 6
                    && mouseY >= Math.max(rowY, top) && mouseY < Math.min(rowY + ROW_HEIGHT, bottom);
            boolean isSelected = selected.contains(entry.id());
            if (isSelected) {
                graphics.fill(panelX + 6, rowY, panelX + PANEL_WIDTH - 6, rowY + ROW_HEIGHT, 0xFF2F4F2F);
            } else if (hovering) {
                graphics.fill(panelX + 6, rowY, panelX + PANEL_WIDTH - 6, rowY + ROW_HEIGHT, 0xFF3A3A3A);
            }
            ItemStack icon = iconOf(entry);
            if (!icon.isEmpty()) {
                graphics.renderItem(icon, panelX + 10, rowY + 2);
            }
            String label = GuiText.truncate(font, entry.label(), textWidth);
            graphics.drawString(font, label, panelX + 10 + ICON_SIZE + 4, rowY + 2, 0xFFFFFFFF, false);
            String idText = GuiText.truncate(font, entry.id(), textWidth);
            graphics.drawString(font, idText, panelX + 10 + ICON_SIZE + 4, rowY + 11, 0xFF808080, false);
            if (multi && isSelected) {
                graphics.drawString(font, "✔", panelX + PANEL_WIDTH - 20, rowY + 6, 0xFF70E070, false);
            }
        }
        graphics.disableScissor();
        if (filtered.isEmpty()) {
            Component none = Component.translatable("gui.research_lib.edit.no_results");
            graphics.drawString(font, none, panelX + (PANEL_WIDTH - font.width(none)) / 2, top + 8, 0xFF909090, false);
        }
        EditSession.renderStatus(graphics, font, panelX + PANEL_WIDTH / 2, panelY + panelHeight - 38);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= panelX + 6 && mouseX < panelX + PANEL_WIDTH - 6
                && mouseY >= listTop() && mouseY < listBottom()) {
            int index = (int) ((mouseY - listTop() + scroll) / ROW_HEIGHT);
            if (index >= 0 && index < filtered.size()) {
                String id = filtered.get(index).id();
                if (multi) {
                    if (!selected.remove(id)) {
                        selected.add(id);
                    }
                } else {
                    selected.clear();
                    selected.add(id);
                    finish();
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - delta * ROW_HEIGHT));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (multi) {
                finish();
            } else if (filtered.size() == 1) {
                selected.clear();
                selected.add(filtered.get(0).id());
                finish();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
