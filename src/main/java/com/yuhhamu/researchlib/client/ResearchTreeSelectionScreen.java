package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchTree;
import com.yuhhamu.researchlib.core.tree.PendingWorldTreeSelection;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * §13.5's world-creation-time research tree selection, reached via a button added to
 * {@code CreateWorldScreen} (see {@link WorldCreationTreeSelectionHandler}) rather than a true
 * integrated tab widget - see that class's Javadoc for why a standalone screen was chosen over
 * hooking into {@code CreateWorldScreen}'s own tab system.
 *
 * <p><b>Two-column redesign (2026-08-17, user request)</b>: the original version of this screen was
 * a single vertical list of rows with an inline "[x]"/"[ ]" toggle. The user asked for it to instead
 * look and behave like vanilla's "Select Data Packs" screen ({@code PackSelectionScreen}): two
 * side-by-side scrollable columns - "available" (disabled) trees on the left, "enabled" trees on the
 * right - with icon+name rows and a small arrow button on each row that moves it to the other column.
 * This class does <em>not</em> subclass {@code PackSelectionScreen} or its
 * {@code TransferableSelectionList}: those classes are tightly coupled to
 * {@code PackRepository}/{@code Pack}, vanilla's own data-pack model, which has nothing to do with
 * this mod's {@link ResearchTree} registry, and {@code TransferableSelectionList} is itself a
 * package-private inner class not usable from mod code at all. Instead this reimplements just the
 * visual pattern (two bordered columns, icon rows, arrow buttons, header labels, a scrollable
 * viewport) from scratch using only public, stable {@code Screen}/{@code GuiGraphics}/{@code Button}
 * APIs - the same trade-off already documented above for the button-vs-tab decision: matching the
 * vanilla look and feel without depending on vanilla's non-reusable internal plumbing. Scrolling is
 * implemented manually (a per-column integer scroll offset plus mouse-wheel handling) rather than by
 * extending vanilla's {@code AbstractSelectionList}, because that class's real 1.20.1 constructor
 * signature could not be confirmed with full certainty this session (ASM inspection confirms it
 * takes five {@code int} parameters after the {@code Minecraft} instance, but not their exact
 * order/meaning), whereas the manual approach only needs APIs (button placement, manual scissor-free
 * paging, {@code GuiGraphics} drawing primitives) that were individually confirmed against the real
 * compiled dependency jar via {@code diagnostics_verifyMixinTarget}. This also happens to fix a
 * known limitation of the original design (§32 addendum item 3): with a fixed row count no longer
 * hard-capping the tree list, any number of research trees can now be scrolled through instead of
 * silently being left off the screen.</p>
 *
 * <p>Populates its rows straight from {@link ResearchDataManager#trees()} - the very same static
 * registry the server later reads from ({@code ResearchTreeState}) - rather than building any
 * separate resource-manager/pack-repository plumbing of its own. See the design doc for the
 * reasoning and known caveats of this approach (unchanged from the original implementation).</p>
 *
 * <p>Force config (§13.4) is read defensively ({@link #safeForceList}): the SERVER-type
 * {@code ResearchLibServerConfig} spec is not guaranteed to be loaded yet this early in the client
 * lifecycle - a failed read is treated as "no force override" here, exactly as before. This is a
 * display-only concern; {@code ResearchTreeState}'s live evaluation (§13.9) re-checks the real force
 * config independently at actual gameplay time regardless of what this screen showed.</p>
 */
public class ResearchTreeSelectionScreen extends Screen {

    private static final int ROW_HEIGHT = 30;
    private static final int LIST_TOP = 44;
    private static final int OUTER_MARGIN = 20;
    private static final int COLUMN_GAP = 14;
    private static final int ICON_SIZE = 16;
    private static final int ARROW_BUTTON_WIDTH = 18;
    private static final int ROW_INSET = 2;

    /** A single research tree plus its force-config status, computed once per screen instance. */
    private record TreeInfo(ResourceLocation id, ResearchTree tree, boolean forcedEnabled, boolean forcedDisabled) {
        boolean movable() {
            return !forcedEnabled && !forcedDisabled;
        }
    }

    /** One currently-visible list row, enough information for {@link #render} to draw it. */
    private record Row(TreeInfo info, int y, int columnX, int columnWidth, boolean inEnabledColumn) {
    }

    private final Screen parent;

    /** Fixed ordering + force-config flags, computed once on first {@link #init()} and kept stable
     *  across window-resize-triggered re-inits so the two columns don't reshuffle mid-visit. */
    private List<TreeInfo> orderedTrees = List.of();

    private List<Row> rows = List.of();
    private int leftScroll = 0;
    private int rightScroll = 0;

    public ResearchTreeSelectionScreen(Screen parent) {
        super(Component.translatable("gui.research_lib.tree_selection.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (orderedTrees.isEmpty()) {
            orderedTrees = buildOrderedTrees();
        }
        rebuildRows();
    }

    private List<TreeInfo> buildOrderedTrees() {
        Map<ResourceLocation, ResearchTree> trees = new TreeMap<>(ResearchDataManager.trees());
        List<String> forceEnabled = safeForceList(true);
        List<String> forceDisabled = safeForceList(false);

        List<TreeInfo> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ResearchTree> entry : trees.entrySet()) {
            ResourceLocation id = entry.getKey();
            ResearchTree tree = entry.getValue();
            boolean forcedOn = forceEnabled.contains(id.toString());
            boolean forcedOff = !forcedOn && forceDisabled.contains(id.toString());
            result.add(new TreeInfo(id, tree, forcedOn, forcedOff));

            if (!forcedOn && !forcedOff) {
                // Lock in the shown default immediately, even if the player never touches this row -
                // §13.1 treats "the screen was visited and this is what it showed" as the decision.
                boolean checked = PendingWorldTreeSelection.isChecked(id, tree.defaultEnabled());
                PendingWorldTreeSelection.set(id, checked);
            }
        }
        return result;
    }

    private static boolean isChecked(TreeInfo info) {
        if (info.forcedEnabled()) {
            return true;
        }
        if (info.forcedDisabled()) {
            return false;
        }
        return PendingWorldTreeSelection.isChecked(info.id(), info.tree().defaultEnabled());
    }

    /** Rebuilds all widgets from current state. Called on init and after every arrow click / scroll. */
    private void rebuildRows() {
        clearWidgets();

        List<TreeInfo> available = new ArrayList<>();
        List<TreeInfo> enabled = new ArrayList<>();
        for (TreeInfo info : orderedTrees) {
            if (isChecked(info)) {
                enabled.add(info);
            } else {
                available.add(info);
            }
        }

        int listBottom = height - 36;
        int visibleRows = Math.max(1, (listBottom - LIST_TOP) / ROW_HEIGHT);
        leftScroll = clampScroll(leftScroll, available.size(), visibleRows);
        rightScroll = clampScroll(rightScroll, enabled.size(), visibleRows);

        int columnWidth = (width - OUTER_MARGIN * 2 - COLUMN_GAP) / 2;
        int leftX = OUTER_MARGIN;
        int rightX = OUTER_MARGIN + columnWidth + COLUMN_GAP;

        List<Row> newRows = new ArrayList<>();
        addColumnRows(newRows, available, leftScroll, visibleRows, leftX, columnWidth, false);
        addColumnRows(newRows, enabled, rightScroll, visibleRows, rightX, columnWidth, true);
        rows = newRows;

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 75, height - 28, 150, 20)
                .build());
    }

    private static int clampScroll(int scroll, int count, int visibleRows) {
        int max = Math.max(0, count - visibleRows);
        return Math.min(Math.max(scroll, 0), max);
    }

    private void addColumnRows(List<Row> out, List<TreeInfo> column, int scroll, int visibleRows,
                                int columnX, int columnWidth, boolean isEnabledColumn) {
        int shown = Math.min(visibleRows, column.size() - scroll);
        for (int i = 0; i < shown; i++) {
            TreeInfo info = column.get(scroll + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            out.add(new Row(info, y, columnX, columnWidth, isEnabledColumn));

            // Available (left) column rows move right on click; enabled (right) column rows move
            // left - mirroring vanilla's left-list/right-list "move towards the other side" arrows.
            int arrowX = isEnabledColumn ? columnX : columnX + columnWidth - ARROW_BUTTON_WIDTH;
            Button arrow = Button.builder(Component.literal(isEnabledColumn ? "<<" : ">>"), b -> {
                PendingWorldTreeSelection.set(info.id(), !isEnabledColumn);
                rebuildRows();
            }).bounds(arrowX, y, ARROW_BUTTON_WIDTH, ROW_HEIGHT - ROW_INSET).build();
            arrow.active = info.movable();
            addRenderableWidget(arrow);
        }
    }

    private static List<String> safeForceList(boolean enabled) {
        try {
            return List.copyOf(enabled ? ResearchLibServerConfig.forceEnabledTrees() : ResearchLibServerConfig.forceDisabledTrees());
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta == 0) {
            return false;
        }
        int columnWidth = (width - OUTER_MARGIN * 2 - COLUMN_GAP) / 2;
        int leftX = OUTER_MARGIN;
        int rightX = OUTER_MARGIN + columnWidth + COLUMN_GAP;
        int dir = delta > 0 ? -1 : 1;

        if (mouseX >= leftX && mouseX < leftX + columnWidth) {
            leftScroll += dir;
            rebuildRows();
            return true;
        }
        if (mouseX >= rightX && mouseX < rightX + columnWidth) {
            rightScroll += dir;
            rebuildRows();
            return true;
        }
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        graphics.drawCenteredString(font, Component.translatable("gui.research_lib.tree_selection.hint"), width / 2, 20, 0xA0A0A0);

        int columnWidth = (width - OUTER_MARGIN * 2 - COLUMN_GAP) / 2;
        int leftX = OUTER_MARGIN;
        int rightX = OUTER_MARGIN + columnWidth + COLUMN_GAP;
        int listBottom = height - 36;

        graphics.drawCenteredString(font, Component.translatable("gui.research_lib.tree_selection.column_available"),
                leftX + columnWidth / 2, LIST_TOP - 12, 0xE0E0E0);
        graphics.drawCenteredString(font, Component.translatable("gui.research_lib.tree_selection.column_enabled"),
                rightX + columnWidth / 2, LIST_TOP - 12, 0xE0E0E0);

        graphics.renderOutline(leftX - 2, LIST_TOP - 2, columnWidth + 4, listBottom - LIST_TOP + 4, 0xFF8B8B8B);
        graphics.renderOutline(rightX - 2, LIST_TOP - 2, columnWidth + 4, listBottom - LIST_TOP + 4, 0xFF8B8B8B);

        if (orderedTrees.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.research_lib.tree_selection.empty"), width / 2, LIST_TOP, 0x808080);
        }

        for (Row row : rows) {
            TreeInfo info = row.info();
            boolean enabledColumn = row.inEnabledColumn();
            int labelX = row.columnX() + (enabledColumn ? ARROW_BUTTON_WIDTH + 4 : 4);

            Item item = BuiltInRegistries.ITEM.getOptional(info.tree().icon()).orElse(Items.BARRIER);
            graphics.renderItem(new ItemStack(item), labelX, row.y() + 2);

            // §81 (2026-10-31, レビュー「行テキストが打ち切られず、矢印ボタンの下を通って
            // 隣の列まで流れる」): a tree's display name is datapack text, and the row never
            // clipped it - a long one ran under this column's arrow button and kept going into the
            // other column's rows, where it read as that tree's name. The usable right edge differs
            // per column because the arrow sits on the inside edge of each: the available (left)
            // column's arrow is at its right, the enabled column's at its left. Both end up with
            // columnWidth - 44 px (about 142 at the default window), which is what the rows get.
            int textX = labelX + ICON_SIZE + 4;
            int textRight = enabledColumn
                    ? row.columnX() + row.columnWidth() - 2
                    : row.columnX() + row.columnWidth() - ARROW_BUTTON_WIDTH - 2;
            graphics.drawString(font, GuiText.truncate(font,
                            Component.translatable(info.tree().displayName()).getString(),
                            Math.max(0, textRight - textX)),
                    textX, row.y() + 3, 0xFFFFFF, false);

            // The force-config note starts at labelX (under the icon), so it has the icon's width
            // more room than the name - truncated against the same right edge.
            int noteWidth = Math.max(0, textRight - labelX);
            if (info.forcedEnabled()) {
                graphics.drawString(font, GuiText.truncate(font,
                                Component.translatable("gui.research_lib.tree_selection.forced_enabled").getString(), noteWidth),
                        labelX, row.y() + 18, 0x60C060, false);
            } else if (info.forcedDisabled()) {
                graphics.drawString(font, GuiText.truncate(font,
                                Component.translatable("gui.research_lib.tree_selection.forced_disabled").getString(), noteWidth),
                        labelX, row.y() + 18, 0xE06060, false);
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
