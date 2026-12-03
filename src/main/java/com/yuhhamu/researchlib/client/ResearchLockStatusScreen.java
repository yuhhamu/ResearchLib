package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.network.LockStatusSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * §28: op-only debug screen listing every currently-gated recipe/element(item+block)/action/
 * brewing lock for whichever player ran {@code /research locks}, color-coded locked (warning,
 * red) vs. unlocked (green), with an even stronger "unreachable" warning (§28.3) for a locked
 * entry no loaded node actually reveals (a configuration mistake, not just "not yet researched").
 * Clicking a locked-with-a-known-revealer-node entry jumps to that node in {@link
 * ResearchTreeScreen} (its existing {@code focusNodeId} constructor, the same navigation §12.2's
 * JEI "研究へ" button already uses). Populated entirely from {@link ClientLockStatusData}'s cached
 * {@link LockStatusSyncPacket} snapshot - this screen never queries the server itself, it is only
 * ever opened as a reaction to that packet arriving (§28.4).
 *
 * <p>Permission: reachable via two paths - the op-level-2 {@code /research locks} command (§28.3's
 * "権限: op限定" decision), and (§31) an op-only button on {@code ResearchTreeScreen} that sends a
 * dedicated {@code RequestLockStatusPacket} instead. There is still no client-side permission gate
 * in this screen itself; both paths are guarded server-side (the command by its parent node's
 * {@code .requires(...)}, the packet by its own independent {@code hasPermissions(2)} check, §31) -
 * a non-op player's server never sends this packet in the first place, regardless of which path was
 * used to ask for it.</p>
 */
public class ResearchLockStatusScreen extends Screen {

    private static final int ROW_HEIGHT = 16;
    private static final int ICON_SIZE = 16;
    private static final int LIST_TOP = 26;
    private static final int LIST_MARGIN = 12;

    private enum RowType {HEADER, ENTRY, EMPTY}

    /**
     * §81 (2026-10-31, 実機「ロック状況画面がレジストリIDの生表示」): {@code line} and
     * {@code icon} are built once, when the rows are, instead of per frame.
     *
     * <p>The screen used to print {@code row.displayId()} straight into the row - the reviewer saw
     * {@code minecraft:cooked_cod_from_campfire_cooking [解禁済み]}, which names a recipe nobody
     * can place from memory. Now each row carries the display name of the thing it is about plus
     * its item icon, and the raw id is only used when nothing can be resolved (an id for something
     * this client does not have is exactly when the id IS the information). It also stops the
     * previous per-frame {@code Component#getString} + string concatenation for every visible
     * row.</p>
     */
    private record Row(RowType type, Component headerLabel, String line, ItemStack icon,
                        boolean unlocked, boolean impossible, List<ResourceLocation> revealerNodes) {

        static Row header(Component label) {
            return new Row(RowType.HEADER, label, null, ItemStack.EMPTY, false, false, List.of());
        }

        static Row empty() {
            return new Row(RowType.EMPTY, null, null, ItemStack.EMPTY, false, false, List.of());
        }

        static Row entry(String label, ItemStack icon, boolean unlocked, List<ResourceLocation> revealers, String suffix) {
            boolean impossible = !unlocked && revealers.isEmpty();
            Component statusLabel = Component.translatable(unlocked
                    ? "gui.research_lib.lock_status.unlocked" : "gui.research_lib.lock_status.locked");
            String line = (impossible ? "! " : "") + label + (suffix == null ? "" : suffix)
                    + "  [" + statusLabel.getString() + "]";
            return new Row(RowType.ENTRY, null, line, icon, unlocked, impossible, revealers);
        }
    }

    private List<Row> rows = List.of();
    private double scroll = 0;

    public ResearchLockStatusScreen() {
        super(Component.translatable("gui.research_lib.lock_status.title"));
    }

    @Override
    protected void init() {
        super.init();
        rows = buildRows();
    }

    private List<Row> buildRows() {
        LockStatusSyncPacket data = ClientLockStatusData.last();
        List<Row> list = new ArrayList<>();
        if (data == null) {
            return list;
        }

        list.add(Row.header(Component.translatable("gui.research_lib.lock_status.recipes")));
        if (data.recipes().isEmpty()) {
            list.add(Row.empty());
        }
        for (LockStatusSyncPacket.RecipeEntry e : data.recipes()) {
            // §81: a recipe id means nothing to a player, but its result item does - and the
            // result is what the lock actually stops them making.
            ItemStack result = recipeResult(e.recipeId());
            String label = result.isEmpty() ? e.recipeId().toString() : result.getHoverName().getString();
            list.add(Row.entry(label, result, e.unlocked(), e.revealerNodes(), null));
        }

        list.add(Row.header(Component.translatable("gui.research_lib.lock_status.items")));
        if (data.items().isEmpty()) {
            list.add(Row.empty());
        }
        for (LockStatusSyncPacket.ElementEntry e : data.items()) {
            ItemStack stack = itemStackOf(e.id());
            String label = stack.isEmpty() ? e.id().toString() : stack.getHoverName().getString();
            list.add(Row.entry(label, stack, e.unlocked(), e.revealerNodes(), null));
        }

        list.add(Row.header(Component.translatable("gui.research_lib.lock_status.blocks")));
        if (data.blocks().isEmpty()) {
            list.add(Row.empty());
        }
        for (LockStatusSyncPacket.ElementEntry e : data.blocks()) {
            // §81: blocks had no icon at all before. Most have an item form, which is both the
            // icon and the name the player knows them by.
            ItemStack stack = itemStackOf(e.id());
            String label = BuiltInRegistries.BLOCK.getOptional(e.id())
                    .map(block -> block.getName().getString())
                    .orElseGet(() -> stack.isEmpty() ? e.id().toString() : stack.getHoverName().getString());
            list.add(Row.entry(label, stack, e.unlocked(), e.revealerNodes(), null));
        }

        list.add(Row.header(Component.translatable("gui.research_lib.lock_status.actions")));
        if (data.actions().isEmpty()) {
            list.add(Row.empty());
        }
        for (LockStatusSyncPacket.ActionEntry e : data.actions()) {
            // §81: an action id has no registry to look a name up in. Kept as the id - the only
            // row type where the id genuinely IS the readable form (research_lib:crop_harvest).
            list.add(Row.entry(e.actionId().toString(), ItemStack.EMPTY, e.unlocked(), e.revealerNodes(), null));
        }

        list.add(Row.header(Component.translatable("gui.research_lib.lock_status.brewing")));
        if (data.brewing().isEmpty()) {
            list.add(Row.empty());
        }
        for (LockStatusSyncPacket.BrewingEntry e : data.brewing()) {
            String suffix = e.basePotion().map(p -> " (base: " + p + ")").orElse("");
            ItemStack stack = itemStackOf(e.ingredient());
            String label = stack.isEmpty() ? e.ingredient().toString() : stack.getHoverName().getString();
            list.add(Row.entry(label, stack, e.unlocked(), e.revealerNodes(), suffix));
        }

        return list;
    }

    /** §81: {@code id} as an item stack, or {@link ItemStack#EMPTY} if this client has no such item
     * (an id from a mod the server has and the client does not - then the id is all there is). */
    private static ItemStack itemStackOf(ResourceLocation id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** §81: the result of the recipe {@code id}, for its row's name and icon. The client's own
     * {@code RecipeManager} is authoritative here - the server syncs the full recipe list on join -
     * and an id it does not know (a recipe removed by a datapack after the snapshot, say) simply
     * yields EMPTY and the row falls back to the id. */
    private ItemStack recipeResult(ResourceLocation id) {
        if (minecraft == null || minecraft.level == null) {
            return ItemStack.EMPTY;
        }
        Optional<? extends Recipe<?>> recipe = minecraft.level.getRecipeManager().byKey(id);
        if (recipe.isEmpty()) {
            return ItemStack.EMPTY;
        }
        try {
            return recipe.get().getResultItem(minecraft.level.registryAccess());
        } catch (RuntimeException ex) {
            // Some special recipes build their result from a container and throw without one.
            return ItemStack.EMPTY;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);

        int listBottom = height - 8;
        int listLeft = LIST_MARGIN;
        int listWidth = width - LIST_MARGIN * 2;
        int visibleHeight = Math.max(0, listBottom - LIST_TOP);
        int contentHeight = rows.size() * ROW_HEIGHT;
        double maxScroll = Math.max(0, contentHeight - visibleHeight);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        graphics.enableScissor(listLeft, LIST_TOP, listLeft + listWidth, listBottom);
        int y = LIST_TOP - (int) scroll;
        for (Row row : rows) {
            if (y + ROW_HEIGHT >= LIST_TOP && y <= listBottom) {
                boolean hovering = mouseX >= listLeft && mouseX < listLeft + listWidth && mouseY >= y && mouseY < y + ROW_HEIGHT;
                drawRow(graphics, row, listLeft, y, listWidth, hovering);
            }
            y += ROW_HEIGHT;
        }
        graphics.disableScissor();

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawRow(GuiGraphics graphics, Row row, int x, int y, int width, boolean hovering) {
        switch (row.type()) {
            case HEADER -> {
                graphics.fill(x, y, x + width, y + ROW_HEIGHT, 0xFF2A2A2A);
                graphics.drawString(font, row.headerLabel(), x + 4, y + 4, 0xFFE0E0E0);
            }
            case EMPTY -> graphics.drawString(font, Component.translatable("gui.research_lib.lock_status.empty"), x + 12, y + 4, 0xFF888888);
            case ENTRY -> {
                int bg = row.impossible() ? 0xFFB01010 : (row.unlocked() ? 0xFF215A21 : 0xFF7A2A2A);
                if (hovering && !row.revealerNodes().isEmpty()) {
                    bg = row.unlocked() ? 0xFF2C7A2C : (row.impossible() ? 0xFFD01818 : 0xFF9A3A3A);
                }
                graphics.fill(x + 2, y + 1, x + width - 2, y + ROW_HEIGHT - 1, bg);

                int textX = x + 6;
                if (!row.icon().isEmpty()) {
                    graphics.renderItem(row.icon(), x + 4, y);
                    textX = x + 4 + ICON_SIZE + 4;
                }

                int color = row.impossible() ? 0xFFFFD0D0 : (row.unlocked() ? 0xFFC8FFC8 : 0xFFFFD8D8);
                // §81: the fourth copy of the ellipsis helper is gone (and with it the one whose
                // guard differed) - see client/ui/GuiText.
                graphics.drawString(font, GuiText.truncate(font, row.line(), width - (textX - x) - 6), textX, y + 4, color);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int listBottom = height - 8;
        int listLeft = LIST_MARGIN;
        int listWidth = width - LIST_MARGIN * 2;
        if (mouseX >= listLeft && mouseX < listLeft + listWidth && mouseY >= LIST_TOP && mouseY < listBottom) {
            int y = LIST_TOP - (int) scroll;
            for (Row row : rows) {
                if (mouseY >= y && mouseY < y + ROW_HEIGHT) {
                    if (row.type() == RowType.ENTRY && !row.revealerNodes().isEmpty()) {
                        ResourceLocation targetNode = row.revealerNodes().get(0);
                        Minecraft.getInstance().setScreen(new ResearchTreeScreen(targetNode));
                    }
                    return true;
                }
                y += ROW_HEIGHT;
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll -= delta * ROW_HEIGHT * 2;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
