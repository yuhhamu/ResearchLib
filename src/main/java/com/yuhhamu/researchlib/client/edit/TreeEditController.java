package com.yuhhamu.researchlib.client.edit;

import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * §82: the FTB Quests-style edit mode of the research tree screen.
 *
 * <p>What it owns, in FTB Quests terms: the right-click context menu (edit / connect / duplicate /
 * reset position / delete on a node, new node on empty canvas), drag-to-move with snap to the slot grid,
 * and the "connect" mode in which clicking a second node makes it depend on the first. Everything is
 * applied the moment it is done ({@link EditSession}); there is no save button.</p>
 *
 * <p>The tree screen stays in charge of drawing nodes and of its own camera; it forwards mouse/keyboard
 * events here first while edit mode is on, asks {@link #slotOverride} where to draw a node that is being
 * moved (or was just moved and has not been echoed back by the server yet), and calls {@link #render}
 * last to put the menu and the connect line on top.</p>
 */
public final class TreeEditController {

    private static final int DRAG_THRESHOLD = 4;
    private static final long DOUBLE_CLICK_MS = 350L;
    private static final long PENDING_MOVE_TTL_MS = 8000L;
    private static final int MENU_ITEM_HEIGHT = 14;
    private static final int MENU_Z = 450;

    private record MenuItem(Component label, Runnable action) {
    }

    private record PendingMove(int x, int y, long expiresAtMs) {
    }

    private final TreeEditHost host;
    private boolean enabled;

    // ---- drag-to-move ----
    private ResourceLocation pressedNode;
    private double pressX;
    private double pressY;
    private int grabDx;
    private int grabDy;
    private boolean moved;
    private int previewX;
    private int previewY;
    private final Map<ResourceLocation, PendingMove> pendingMoves = new HashMap<>();

    // ---- connect mode ----
    private ResourceLocation connectSource;

    /**
     * §92 (2026-12-03, ユーザー要望「前提と配置にスポイトマークのボタンを作成し、クリックでその場所・ノードを
     * 指定できるようにしてください」): an eyedropper pick started from {@link NodeConfigScreen}. The popup
     * steps aside, the next canvas click picks a node ({@code onNode}) or a slot ({@code onSlot}), and
     * the same popup instance ({@code back}) comes back with its unsaved edits intact. Right click or
     * Esc cancels. Static, so it survives a tree screen being rebuilt underneath.
     */
    public record PickRequest(ResourceLocation exclude, Consumer<ResourceLocation> onNode,
                              BiConsumer<Integer, Integer> onSlot, Screen back) {
        boolean slot() {
            return onSlot != null;
        }
    }

    private static PickRequest pick;

    /** §92: hands the screen to the tree (the popup's parent) until the pick is made or cancelled. */
    public static void beginPick(PickRequest request, Screen tree) {
        pick = request;
        Minecraft.getInstance().setScreen(tree);
    }

    private static void endPick(boolean accepted, ResourceLocation node, int slotX, int slotY) {
        PickRequest request = pick;
        pick = null;
        if (request == null) {
            return;
        }
        if (accepted) {
            if (request.slot()) {
                request.onSlot().accept(slotX, slotY);
            } else {
                request.onNode().accept(node);
            }
        }
        Minecraft.getInstance().setScreen(request.back());
    }

    /** The slot whose cell contains the pixel (editSlotXAt/YAt round to the nearest left/top edge). */
    private int[] slotUnder(double mouseX, double mouseY) {
        int[] origin = host.editSlotToScreen(0, 0);
        int pitchX = Math.max(1, host.editSlotToScreen(1, 0)[0] - origin[0]);
        int pitchY = Math.max(1, host.editSlotToScreen(0, 1)[1] - origin[1]);
        return new int[]{clampSlot(host.editSlotXAt(mouseX - pitchX / 2.0)), clampSlot(host.editSlotYAt(mouseY - pitchY / 2.0))};
    }

    // ---- context menu ----
    private final List<MenuItem> menu = new ArrayList<>();
    private int menuX;
    private int menuY;
    private int menuWidth;

    private ResourceLocation lastClickNode;
    private long lastClickMs;

    public TreeEditController(TreeEditHost host) {
        this.host = host;
    }

    // ------------------------------------------------------------------ state

    public boolean enabled() {
        return enabled;
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    public void setEnabled(boolean on) {
        enabled = on;
        cancelTransient();
        if (on) {
            EditSession.requestRefresh();
        }
    }

    private void cancelTransient() {
        menu.clear();
        connectSource = null;
        pressedNode = null;
        moved = false;
    }

    /** True while a menu or an in-progress drag owns the cursor, so the node tooltip stays out of the way. */
    public boolean blocksHover() {
        return enabled && (!menu.isEmpty() || moved);
    }

    /**
     * The slot a node should be drawn at instead of its synced one: the live drag preview, or the target
     * of a move already sent but not yet reflected by the tree sync. Null means "use the synced slot".
     */
    public int[] slotOverride(ResourceLocation id) {
        if (!enabled) {
            return null;
        }
        if (moved && id.equals(pressedNode)) {
            return new int[]{previewX, previewY};
        }
        PendingMove pending = pendingMoves.get(id);
        if (pending == null) {
            return null;
        }
        TreeSyncPacket.NodeEntry synced = ClientResearchTreeData.node(id);
        if (System.currentTimeMillis() > pending.expiresAtMs() || synced == null
                || (synced.row() == pending.x() && synced.column() == pending.y())) {
            pendingMoves.remove(id);
            return null;
        }
        return new int[]{pending.x(), pending.y()};
    }

    // ------------------------------------------------------------------ mouse

    /** Menu clicks. Runs before every other click handler of the screen; a click outside only closes the menu. */
    public boolean handleMenuClick(double mouseX, double mouseY, int button) {
        if (!enabled || menu.isEmpty()) {
            return false;
        }
        int index = menuIndexAt(mouseX, mouseY);
        if (index >= 0 && button == 0) {
            Runnable action = menu.get(index).action();
            menu.clear();
            action.run();
        } else {
            menu.clear();
        }
        return true;
    }

    /** Canvas clicks (the part of the screen right of the side panel). Returns true when consumed. */
    public boolean handleCanvasClick(double mouseX, double mouseY, int button) {
        if (pick != null) {
            if (button == 1) {
                endPick(false, null, 0, 0);
            } else if (button == 0) {
                if (pick.slot()) {
                    if (!host.editBlocked()) {
                        int[] slot = slotUnder(mouseX, mouseY);
                        endPick(true, null, slot[0], slot[1]);
                    }
                } else {
                    ResourceLocation hit = host.editNodeAt(mouseX, mouseY);
                    if (hit != null && !hit.equals(pick.exclude())) {
                        endPick(true, hit, 0, 0);
                    }
                }
            }
            return true;
        }
        if (!enabled || host.editBlocked()) {
            return false;
        }
        ResourceLocation hit = host.editNodeAt(mouseX, mouseY);

        if (connectSource != null) {
            if (button == 0 && hit != null && !hit.equals(connectSource)) {
                boolean had = EditSession.hasPrerequisite(hit, connectSource);
                EditSession.togglePrerequisite(hit, connectSource);
                EditSession.notify(Component.translatable(had ? "gui.research_lib.edit.disconnected" : "gui.research_lib.edit.connected",
                        connectSource.getPath(), hit.getPath()), false);
            }
            connectSource = null;
            return true;
        }

        if (button == 1) {
            openMenu(hit, mouseX, mouseY);
            return true;
        }
        if (button == 0 && hit != null) {
            host.editSelect(hit);
            long now = System.currentTimeMillis();
            boolean doubleClick = hit.equals(lastClickNode) && now - lastClickMs <= DOUBLE_CLICK_MS;
            lastClickNode = doubleClick ? null : hit;
            lastClickMs = doubleClick ? 0L : now;
            if (doubleClick) {
                openConfig(hit);
                return true;
            }
            int[] box = host.editNodeBox(hit);
            pressedNode = hit;
            pressX = mouseX;
            pressY = mouseY;
            grabDx = box == null ? 0 : (int) mouseX - box[0];
            grabDy = box == null ? 0 : (int) mouseY - box[1];
            moved = false;
            return true;
        }
        return false;
    }

    public boolean handleDrag(double mouseX, double mouseY, int button) {
        if (!enabled || pressedNode == null || button != 0) {
            return false;
        }
        if (!moved && Math.abs(mouseX - pressX) <= DRAG_THRESHOLD && Math.abs(mouseY - pressY) <= DRAG_THRESHOLD) {
            return true;
        }
        moved = true;
        previewX = clampSlot(host.editSlotXAt(mouseX - grabDx));
        previewY = clampSlot(host.editSlotYAt(mouseY - grabDy));
        return true;
    }

    public boolean handleRelease(double mouseX, double mouseY, int button) {
        if (!enabled || pressedNode == null || button != 0) {
            return false;
        }
        ResourceLocation id = pressedNode;
        boolean wasMoved = moved;
        pressedNode = null;
        moved = false;
        if (wasMoved) {
            int[] current = host.editSlotOf(id);
            if (current == null || current[0] != previewX || current[1] != previewY) {
                EditSession.setPosition(id, previewX, previewY);
                pendingMoves.put(id, new PendingMove(previewX, previewY, System.currentTimeMillis() + PENDING_MOVE_TTL_MS));
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ keyboard

    public boolean handleKey(int keyCode) {
        if (pick != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            endPick(false, null, 0, 0);
            return true;
        }
        if (!enabled) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (!menu.isEmpty() || connectSource != null) {
                cancelTransient();
                return true;
            }
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_DELETE && menu.isEmpty()) {
            ResourceLocation selected = host.editSelected();
            if (selected != null && EditSession.has(selected)) {
                confirmDelete(selected);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ actions

    private void openMenu(ResourceLocation node, double mouseX, double mouseY) {
        menu.clear();
        if (node != null) {
            host.editSelect(node);
            menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.edit"), () -> openConfig(node)));
            menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.connect"), () -> connectSource = node));
            menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.duplicate"), () -> duplicate(node)));
            if (EditSession.hasPosition(node)) {
                menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.reset_position"),
                        () -> {
                            EditSession.clearPosition(node);
                            pendingMoves.remove(node);
                        }));
            }
            menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.delete"), () -> confirmDelete(node)));
        } else {
            int slotX = clampSlot(host.editSlotXAt(mouseX - 12));
            int slotY = clampSlot(host.editSlotYAt(mouseY - 12));
            menu.add(new MenuItem(Component.translatable("gui.research_lib.edit.menu.new"), () -> createAt(slotX, slotY)));
        }
        Font font = host.editFont();
        int widest = 0;
        for (MenuItem item : menu) {
            widest = Math.max(widest, font.width(item.label()));
        }
        menuWidth = widest + 16;
        int height = menu.size() * MENU_ITEM_HEIGHT + 4;
        menuX = (int) Math.max(2, Math.min(mouseX, host.editScreenWidth() - menuWidth - 2));
        menuY = (int) Math.max(2, Math.min(mouseY, host.editScreenHeight() - height - 2));
    }

    private void createAt(int slotX, int slotY) {
        ResourceLocation selected = host.editSelected();
        ResourceLocation category = selected == null ? null : EditSession.categoryOf(selected);
        ResourceLocation id = EditSession.createNode(slotX, slotY, category);
        pendingMoves.put(id, new PendingMove(slotX, slotY, System.currentTimeMillis() + PENDING_MOVE_TTL_MS));
        host.editSelect(id);
        openConfig(id);
    }

    private void duplicate(ResourceLocation source) {
        int[] slot = host.editSlotOf(source);
        int x = slot == null ? 0 : slot[0] + 1;
        int y = slot == null ? 0 : slot[1];
        int guard = 0;
        while (host.editSlotOccupied(x, y, null) && guard++ < 64) {
            x++;
        }
        x = clampSlot(x);
        ResourceLocation id = EditSession.duplicate(source, x, y);
        if (id != null) {
            pendingMoves.put(id, new PendingMove(x, y, System.currentTimeMillis() + PENDING_MOVE_TTL_MS));
            host.editSelect(id);
        }
    }

    /** §93: opens a node's settings from outside the canvas (the left list's double-click). */
    public void openConfigFor(ResourceLocation id) {
        if (enabled) {
            openConfig(id);
        }
    }

    private void openConfig(ResourceLocation id) {
        if (!EditSession.has(id)) {
            EditSession.notify(Component.translatable("gui.research_lib.edit.not_loaded"), true);
            EditSession.requestRefresh();
            return;
        }
        int[] slot = host.editSlotOf(id);
        Minecraft.getInstance().setScreen(new NodeConfigScreen(host.editScreen(), id, slot));
    }

    private void confirmDelete(ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                EditSession.delete(id);
                if (id.equals(host.editSelected())) {
                    host.editSelect(null);
                }
            }
            mc.setScreen(host.editScreen());
        }, Component.translatable("gui.research_lib.edit.delete_title"),
                Component.translatable("gui.research_lib.edit.delete_message", id.toString())));
    }

    private static int clampSlot(int v) {
        int limit = ResearchNode.LayoutPosition.LIMIT;
        return Math.max(-limit, Math.min(limit, v));
    }

    // ------------------------------------------------------------------ drawing

    /** Called last by the tree screen's render(): slot outline, connect line, banner, menu. */
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        if (pick != null) {
            renderPick(graphics, mouseX, mouseY);
            return;
        }
        if (!enabled) {
            return;
        }
        Font font = host.editFont();
        int canvasLeft = host.editCanvasLeft();

        graphics.enableScissor(canvasLeft, 0, host.editScreenWidth(), host.editScreenHeight());
        if (moved && pressedNode != null) {
            int[] topLeft = host.editSlotToScreen(previewX, previewY);
            int[] box = host.editNodeBox(pressedNode);
            int size = box == null ? 24 : box[2];
            int color = host.editSlotOccupied(previewX, previewY, pressedNode) ? 0xFFFF6060 : 0xFF70E070;
            outline(graphics, topLeft[0] - 2, topLeft[1] - 2, size + 4, color);
        }
        if (connectSource != null) {
            int[] box = host.editNodeBox(connectSource);
            if (box != null) {
                outline(graphics, box[0] - 2, box[1] - 2, box[2] + 4, 0xFFFFD24A);
                line(graphics, box[0] + box[2] / 2, box[1] + box[2] / 2, mouseX, mouseY, 0xFFFFD24A);
            }
        }
        graphics.disableScissor();

        // Banner: one short word, centred over the canvas.
        Component banner = connectSource != null
                ? Component.translatable("gui.research_lib.edit.connect_hint")
                : Component.translatable(EditSession.busy() ? "gui.research_lib.edit.saving" : "gui.research_lib.edit.banner");
        int centerX = canvasLeft + (host.editScreenWidth() - canvasLeft) / 2;
        int w = font.width(banner);
        graphics.fill(centerX - w / 2 - 5, 3, centerX + w / 2 + 5, 15, 0xC0000000);
        graphics.drawString(font, banner, centerX - w / 2, 5, connectSource != null ? 0xFFFFD24A : 0xFF70C0FF, false);

        if (!menu.isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, MENU_Z);
            int height = menu.size() * MENU_ITEM_HEIGHT + 4;
            graphics.fill(menuX - 1, menuY - 1, menuX + menuWidth + 1, menuY + height + 1, 0xFF000000);
            graphics.fill(menuX, menuY, menuX + menuWidth, menuY + height, 0xFF2B2B2B);
            int hovered = menuIndexAt(mouseX, mouseY);
            for (int i = 0; i < menu.size(); i++) {
                int y = menuY + 2 + i * MENU_ITEM_HEIGHT;
                if (i == hovered) {
                    graphics.fill(menuX + 1, y, menuX + menuWidth - 1, y + MENU_ITEM_HEIGHT, 0xFF3A6EA5);
                }
                graphics.drawString(font, menu.get(i).label(), menuX + 8, y + 3, 0xFFFFFFFF, false);
            }
            graphics.pose().popPose();
        }
    }

    /** §92: the pick's banner, the node it is for, and what a click would pick. */
    private void renderPick(GuiGraphics graphics, int mouseX, int mouseY) {
        Font font = host.editFont();
        int canvasLeft = host.editCanvasLeft();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, MENU_Z);
        graphics.enableScissor(canvasLeft, 0, host.editScreenWidth(), host.editScreenHeight());
        int[] self = pick.exclude() == null ? null : host.editNodeBox(pick.exclude());
        if (self != null) {
            outline(graphics, self[0] - 2, self[1] - 2, self[2] + 4, 0xFF9A9A9A);
        }
        if (mouseX >= canvasLeft) {
            if (pick.slot()) {
                if (!host.editBlocked()) {
                    int[] slot = slotUnder(mouseX, mouseY);
                    int[] topLeft = host.editSlotToScreen(slot[0], slot[1]);
                    int size = self == null ? 24 : self[2];
                    int color = host.editSlotOccupied(slot[0], slot[1], pick.exclude()) ? 0xFFFF6060 : 0xFF70E070;
                    outline(graphics, topLeft[0] - 2, topLeft[1] - 2, size + 4, color);
                }
            } else {
                ResourceLocation hit = host.editNodeAt(mouseX, mouseY);
                int[] box = hit == null || hit.equals(pick.exclude()) ? null : host.editNodeBox(hit);
                if (box != null) {
                    outline(graphics, box[0] - 2, box[1] - 2, box[2] + 4, 0xFFFFD24A);
                }
            }
        }
        graphics.disableScissor();
        Component banner = Component.translatable(pick.slot() ? "gui.research_lib.edit.pick_slot" : "gui.research_lib.edit.pick_node");
        int centerX = canvasLeft + (host.editScreenWidth() - canvasLeft) / 2;
        int w = font.width(banner);
        graphics.fill(centerX - w / 2 - 5, 3, centerX + w / 2 + 5, 15, 0xC0000000);
        graphics.drawString(font, banner, centerX - w / 2, 5, 0xFFFFD24A, false);
        graphics.pose().popPose();
    }

    private int menuIndexAt(double mouseX, double mouseY) {
        if (menu.isEmpty() || mouseX < menuX || mouseX >= menuX + menuWidth) {
            return -1;
        }
        int rel = (int) mouseY - (menuY + 2);
        if (rel < 0) {
            return -1;
        }
        int index = rel / MENU_ITEM_HEIGHT;
        return index < menu.size() ? index : -1;
    }

    private static void outline(GuiGraphics graphics, int x, int y, int size, int color) {
        graphics.fill(x, y, x + size, y + 1, color);
        graphics.fill(x, y + size - 1, x + size, y + size, color);
        graphics.fill(x, y, x + 1, y + size, color);
        graphics.fill(x + size - 1, y, x + size, y + size, color);
    }

    /** Dotted straight line - drawn with 1px fills so it needs no render-type plumbing. */
    private static void line(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int dx = x2 - x1;
        int dy = y2 - y1;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        for (int i = 0; i <= steps; i += 3) {
            int x = x1 + (steps == 0 ? 0 : dx * i / steps);
            int y = y1 + (steps == 0 ? 0 : dy * i / steps);
            graphics.fill(x, y, x + 2, y + 2, color);
        }
    }
}
