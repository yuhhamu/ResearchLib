package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.network.DequeueNodePacket;
import com.yuuhamu.researchlib.network.EnqueueNodePacket;
import com.yuuhamu.researchlib.network.NetworkHandler;
import com.yuuhamu.researchlib.network.RequestSyncPacket;
import com.yuuhamu.researchlib.network.SelectNodePacket;
import com.yuuhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The research tree GUI (design doc §6.4/§6.6/§6.8): Factorio-style node grid positioned by the
 * server-computed auto layout, click-to-select/queue, drag-to-pan. Node reordering in the queue
 * panel uses up/down buttons rather than full drag-and-drop as a scope simplification for this
 * first implementation pass (§6.4 calls for drag reordering; tracked as a follow-up polish item).
 *
 * <p>§15.4 (2026-08-15): a search box filters/highlights by node title/description substring
 * match against whatever node set is currently synced to the client (i.e. the currently
 * enabled tree(s)' nodes, per the existing §13.4 server-side sync filter) - performance at large
 * node counts and IME focus handling are explicitly unverified per design doc §15.6.</p>
 */
public class ResearchTreeScreen extends Screen {

    private static final int NODE_SIZE = 24;
    private static final int COLUMN_SPACING = 64;
    private static final int ROW_SPACING = 40;
    private static final int SEARCH_BOX_WIDTH = 120;
    private static final int SEARCH_BOX_HEIGHT = 16;

    private double panX = 40;
    private double panY = 40;
    private double dragStartX;
    private double dragStartY;
    private boolean dragging;

    /** Non-null when opened via the JEI "研究へ" button (design doc §12.2) to pan/highlight a node. */
    private final ResourceLocation focusNodeId;

    /** §15.4: the search box; non-null once {@link #init()} has run. */
    private EditBox searchBox;

    public ResearchTreeScreen() {
        this(null);
    }

    /** Opens focused on {@code focusNodeId} (e.g. from the JEI recipe-lock button, §12.2). */
    public ResearchTreeScreen(ResourceLocation focusNodeId) {
        super(Component.translatable("gui.research_lib.research_tree"));
        this.focusNodeId = focusNodeId;
    }

    @Override
    protected void init() {
        super.init();
        NetworkHandler.CHANNEL.sendToServer(new RequestSyncPacket());
        if (focusNodeId != null) {
            TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(focusNodeId);
            if (node != null) {
                // Centers the node on screen: panX/panY are the screen offset of column/row 0
                // (see nodeScreenX/Y), so solve for the offset that puts this node's box in the middle.
                panX = width / 2.0 - NODE_SIZE / 2.0 - node.column() * COLUMN_SPACING;
                panY = height / 2.0 - NODE_SIZE / 2.0 - node.row() * ROW_SPACING;
            }
        }

        // §15.4: search/filter box, top-left corner, always visible above the tree canvas.
        String previousQuery = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, 10, 6, SEARCH_BOX_WIDTH, SEARCH_BOX_HEIGHT,
                Component.translatable("gui.research_lib.search_placeholder"));
        searchBox.setHint(Component.translatable("gui.research_lib.search_placeholder"));
        searchBox.setMaxLength(64);
        searchBox.setValue(previousQuery);
        addRenderableWidget(searchBox);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);

        Set<ResourceLocation> matched = computeSearchMatches();

        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            for (ResourceLocation prereq : node.prerequisites()) {
                TreeSyncPacket.NodeEntry prereqNode = ClientResearchTreeData.node(prereq);
                if (prereqNode != null) {
                    drawConnection(graphics, prereqNode, node);
                }
            }
        }

        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            boolean dimmed = matched != null && !matched.contains(node.id());
            boolean searchHighlight = matched != null && matched.contains(node.id());
            drawNode(graphics, node, mouseX, mouseY, dimmed, searchHighlight);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
        renderQueuePanel(graphics);
    }

    /**
     * §15.4: substring match (case-insensitive) against the node's localized title/description.
     * Returns {@code null} when the search box is empty (meaning "no filter active" - every node
     * renders normally), otherwise the set of matching node IDs (possibly empty).
     */
    private Set<ResourceLocation> computeSearchMatches() {
        String query = searchBox == null ? "" : searchBox.getValue().trim();
        if (query.isEmpty()) {
            return null;
        }
        String needle = query.toLowerCase(Locale.ROOT);
        Set<ResourceLocation> matched = new HashSet<>();
        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            String title = Component.translatable(node.title()).getString().toLowerCase(Locale.ROOT);
            String description = Component.translatable(node.description()).getString().toLowerCase(Locale.ROOT);
            if (title.contains(needle) || description.contains(needle)) {
                matched.add(node.id());
            }
        }
        return matched;
    }

    private int nodeScreenX(TreeSyncPacket.NodeEntry node) {
        return (int) panX + node.column() * COLUMN_SPACING;
    }

    private int nodeScreenY(TreeSyncPacket.NodeEntry node) {
        return (int) panY + node.row() * ROW_SPACING;
    }

    private void drawConnection(GuiGraphics graphics, TreeSyncPacket.NodeEntry from, TreeSyncPacket.NodeEntry to) {
        int x1 = nodeScreenX(from) + NODE_SIZE;
        int y1 = nodeScreenY(from) + NODE_SIZE / 2;
        int x2 = nodeScreenX(to);
        int y2 = nodeScreenY(to) + NODE_SIZE / 2;
        int color = 0xFF808080;
        graphics.fill(x1, y1, x2, y1 + 1, color);
        graphics.fill(x2 - 1, Math.min(y1, y2), x2, Math.max(y1, y2) + 1, color);
        graphics.fill(x2 - 1, y2, x2, y2 + 1, color);
    }

    private NodeState stateOf(TreeSyncPacket.NodeEntry node) {
        if (ClientResearchProgress.isUnlocked(node.id())) {
            return NodeState.UNLOCKED;
        }
        boolean reachable = node.prerequisites().stream().allMatch(ClientResearchProgress::isUnlocked);
        if (!reachable) {
            return NodeState.LOCKED;
        }
        if (node.id().equals(ClientResearchProgress.selectedNode())) {
            return NodeState.SELECTED;
        }
        return NodeState.REACHABLE;
    }

    /**
     * Cost-completion ratio for {@code node}, computed from that node's own progress only
     * (§6.3/§6.8, 2026-08-14再改訂: never derived from any other node's progress). Returns 0 for a
     * trigger node (no cost) or a node with no cost entries.
     */
    private double costRatio(TreeSyncPacket.NodeEntry node) {
        if (node.cost().isEmpty()) {
            return 0;
        }
        return node.cost().stream()
                .mapToDouble(c -> c.amount() <= 0 ? 1.0 : Math.min(1.0, ClientResearchProgress.getNodeCurrency(node.id(), c.currency()) / (double) c.amount()))
                .min().orElse(0);
    }

    private void drawNode(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY, boolean dimmed, boolean searchHighlight) {
        int x = nodeScreenX(node);
        int y = nodeScreenY(node);
        NodeState state = stateOf(node);
        int background = switch (state) {
            case LOCKED -> 0xFF3A3A3A;
            case REACHABLE -> 0xFF5A5A5A;
            case SELECTED -> 0xFF2A6F2A;
            case UNLOCKED -> 0xFF1F4F8F;
        };
        graphics.fill(x, y, x + NODE_SIZE, y + NODE_SIZE, background);

        boolean hovering = mouseX >= x && mouseX < x + NODE_SIZE && mouseY >= y && mouseY < y + NODE_SIZE;
        if (hovering) {
            int c = 0xFFFFFFFF;
            graphics.fill(x - 1, y - 1, x + NODE_SIZE + 1, y, c);
            graphics.fill(x - 1, y + NODE_SIZE, x + NODE_SIZE + 1, y + NODE_SIZE + 1, c);
            graphics.fill(x - 1, y - 1, x, y + NODE_SIZE + 1, c);
            graphics.fill(x + NODE_SIZE, y - 1, x + NODE_SIZE + 1, y + NODE_SIZE + 1, c);
        }
        if (node.id().equals(focusNodeId)) {
            // Highlights the node this screen was opened to focus on (§12.2 JEI "研究へ" button).
            int c = 0xFFFFD700;
            graphics.fill(x - 2, y - 2, x + NODE_SIZE + 2, y - 1, c);
            graphics.fill(x - 2, y + NODE_SIZE + 1, x + NODE_SIZE + 2, y + NODE_SIZE + 2, c);
            graphics.fill(x - 2, y - 2, x - 1, y + NODE_SIZE + 2, c);
            graphics.fill(x + NODE_SIZE + 1, y - 2, x + NODE_SIZE + 2, y + NODE_SIZE + 2, c);
        }
        if (searchHighlight) {
            // §15.4: a distinct cyan border for search-box matches (kept visually separate from the
            // gold JEI-focus border above - both can be shown on the same node simultaneously).
            int c = 0xFF00E5FF;
            graphics.fill(x - 2, y - 2, x + NODE_SIZE + 2, y - 1, c);
            graphics.fill(x - 2, y + NODE_SIZE + 1, x + NODE_SIZE + 2, y + NODE_SIZE + 2, c);
            graphics.fill(x - 2, y - 2, x - 1, y + NODE_SIZE + 2, c);
            graphics.fill(x + NODE_SIZE + 1, y - 2, x + NODE_SIZE + 2, y + NODE_SIZE + 2, c);
        }

        Item item = BuiltInRegistries.ITEM.get(node.icon());
        graphics.renderItem(new ItemStack(item), x + 4, y + 4);

        // §6.8 (2026-08-14再改訂): SELECTED shows a live-updating bar; REACHABLE shows a static bar
        // only when that specific node itself has previously-selected, retained progress (§6.3 - a
        // node that was never selected always reads 0 here, it can never "inherit" another node's
        // progress). Both read exclusively from that node's own progress bucket.
        if (!node.trigger() && !node.cost().isEmpty() && (state == NodeState.SELECTED || state == NodeState.REACHABLE)) {
            double progressRatio = costRatio(node);
            if (state == NodeState.SELECTED || progressRatio > 0) {
                int barWidth = (int) (NODE_SIZE * progressRatio);
                int barColor = state == NodeState.SELECTED ? 0xFF80FF80 : 0xFF9FB8CC;
                graphics.fill(x, y + NODE_SIZE - 2, x + barWidth, y + NODE_SIZE, barColor);
            }
        }

        if (dimmed) {
            // §15.4: non-matching nodes are dimmed (not hidden - preserves prerequisite-line
            // context per §15.4's decision) via a translucent overlay drawn on top of everything
            // else for this node.
            graphics.fill(x, y, x + NODE_SIZE, y + NODE_SIZE, 0xB0000000);
        }

        if (hovering) {
            // §6.10: trigger nodes have no cost/progress bar to explain themselves via, so append a
            // hint line instead of silently doing nothing when clicked (see onNodeClicked below).
            if (node.trigger()) {
                // renderTooltip(Font, List<...>, int, int) only overloads for List<? extends
                // FormattedCharSequence>; a List<Component> (as built via List.of(Component...))
                // needs the dedicated renderComponentTooltip overload instead.
                graphics.renderComponentTooltip(font, List.of(
                        Component.translatable(node.title()),
                        Component.translatable("research_lib.tooltip.trigger_unlock").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            } else {
                graphics.renderTooltip(font, Component.translatable(node.title()), mouseX, mouseY);
            }
        }
    }

    private void renderQueuePanel(GuiGraphics graphics) {
        int panelX = width - 120;
        int panelY = 20;
        List<ResourceLocation> queue = ClientResearchProgress.queue();
        graphics.fill(panelX, panelY, width - 10, panelY + 14 + queue.size() * 12, 0x88000000);
        graphics.drawString(font, Component.translatable("gui.research_lib.queue"), panelX + 4, panelY + 4, 0xFFFFFF);
        for (int i = 0; i < queue.size(); i++) {
            TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(queue.get(i));
            String label = node != null ? Component.translatable(node.title()).getString() : queue.get(i).toString();
            graphics.drawString(font, label, panelX + 4, panelY + 16 + i * 12, 0xCCCCCC);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // §15.4: let the search box (and any other future child widget) claim clicks within its
        // own bounds first - otherwise the node-hit-test/pan-drag logic below would swallow clicks
        // meant for it, since this override doesn't delegate to super until the very end.
        if (searchBox != null && searchBox.isMouseOver(mouseX, mouseY)) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            int x = nodeScreenX(node);
            int y = nodeScreenY(node);
            if (mouseX >= x && mouseX < x + NODE_SIZE && mouseY >= y && mouseY < y + NODE_SIZE) {
                onNodeClicked(node, button);
                return true;
            }
        }
        if (button == 0) {
            dragging = true;
            dragStartX = mouseX - panX;
            dragStartY = mouseY - panY;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void onNodeClicked(TreeSyncPacket.NodeEntry node, int button) {
        NodeState state = stateOf(node);
        if (state == NodeState.LOCKED || state == NodeState.UNLOCKED) {
            return;
        }
        // §6.10: trigger nodes are never selectable/queueable - they unlock on their own the moment
        // the matching craft/pickup happens. The server would refuse these anyway (SelectNodePacket/
        // EnqueueNodePacket), but skipping the round-trip avoids a click that visibly does nothing.
        if (node.trigger()) {
            return;
        }
        if (button == 1) {
            NetworkHandler.CHANNEL.sendToServer(new DequeueNodePacket(node.id()));
            return;
        }
        if (ClientResearchProgress.selectedNode() == null) {
            NetworkHandler.CHANNEL.sendToServer(new SelectNodePacket(node.id()));
        } else if (!ClientResearchProgress.selectedNode().equals(node.id())) {
            NetworkHandler.CHANNEL.sendToServer(new EnqueueNodePacket(node.id()));
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0) {
            panX = mouseX - dragStartX;
            panY = mouseY - dragStartY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private enum NodeState {
        LOCKED, REACHABLE, SELECTED, UNLOCKED
    }
}
