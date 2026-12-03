package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.config.ResearchLibClientConfig;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * §69 (F-3): the always-on research progress HUD.
 *
 * <p>Factorio shows the current research - icon, name, progress bar - permanently in the corner of
 * the game view, and its whole research UX assumes you can see "what is running and how far along"
 * without opening the technology screen. ResearchLib had no such surface at all: the only place
 * progress appeared was inside the lab/bench GUIs (§43/§46) and the tree screen (§60/§68), so a
 * player walking around had no idea whether their labs were even running.</p>
 *
 * <p>Registered as a Forge {@link IGuiOverlay} through {@code RegisterGuiOverlaysEvent} (verified to
 * exist in Forge 1.20.1-47.4.6 by ASM inspection before use) rather than by subscribing to
 * {@code RenderGuiOverlayEvent} and picking an arbitrary vanilla element to draw after: a registered
 * overlay is ordered explicitly against the vanilla stack, participates in Forge's own
 * enable/disable handling, and is simply never invoked in the situations where the HUD as a whole is
 * not drawn.</p>
 *
 * <p>Drawn only when there actually is a research in progress (§60: the head of the queue). With an
 * empty queue nothing at all is drawn - no frame, no placeholder - so the corner is given back to
 * the game.</p>
 */
public final class ResearchHudOverlay implements IGuiOverlay {

    /** Overlay id registered with Forge; also the name shown in Forge's overlay ordering. */
    public static final String ID = "research_progress";

    public static final ResearchHudOverlay INSTANCE = new ResearchHudOverlay();

    /** §79 (2026-10-31, Vault/Preferences/gui-standards.md §2「常時表示する情報量=基本」): 132x41 ->
     * 118x32. The cycle counter is gone - the cycle count is detail, which the standard puts outside
     * "基本". What stays is what the standard does ask for: the icon, the status line
     * (§1「処理に時間がかかる → 進捗・残り時間を出す」) and the bar, whose green/amber split is the
     * 状態色 that says whether anything is actually running.
     *
     * <p>§80 (2026-10-31, ユーザー要望「右上の研究進捗…に、研究中のノードのタイトルを表示して」):
     * the research name is back as the first of two text rows, so 132x38. The icon alone identified
     * the research only for someone who already knew the icon; the name is what makes the HUD
     * readable at a glance, and the user asking for it outranks §79's own reading of 「基本」.
     *
     * <p>The width is sized to the longest status line rather than chosen for looks: the text starts
     * at {@code PADDING + ICON_SIZE + 4} and ends at {@code WIDTH - PADDING}, so 118 already left
     * 90px - enough for 「稼働中の研究所なし」 (81px) and 「残り約10時間30分」 (78px) - and 132
     * leaves 104px, which is for the names (they are the long row now; anything longer is
     * ellipsised by {@link #truncate}). At 100 the status line truncated to 「稼働中…」, which reads
     * as "running" - the opposite of what it means - so a narrower frame would be 不足 under §4 #6
     * rather than 適切. */
    private static final int WIDTH = 132;
    /** §81 (2026-10-31, レビュー「show_eta=false や ETA未取得のとき10pxの空行が
     * 残る」): the frame is as tall as the rows it actually has. §80's flat 38 assumed the status
     * row was always there; with {@code show_eta=false}, or before {@link ClientResearchEta} has an
     * answer, the bottom 10px were empty panel - a hole the player cannot do anything about. The bar
     * is positioned from the chosen height ({@code y + height - PADDING - BAR_HEIGHT}), so it follows
     * automatically instead of leaving the gap above itself. */
    private static final int HEIGHT_WITH_STATUS = 38;
    private static final int HEIGHT_TITLE_ONLY = HEIGHT_WITH_STATUS - 10;
    /** Gap between the HUD and the screen edge it is anchored to. */
    private static final int SCREEN_MARGIN = 4;
    private static final int PADDING = 4;
    private static final int ICON_SIZE = 16;
    private static final int BAR_HEIGHT = 6;

    private static final int BACKGROUND_COLOR = 0xB0000000;
    private static final int BORDER_COLOR = 0xFF4A4A4A;
    private static final int BAR_TRACK_COLOR = 0xFF2B2B2B;
    /** Same green/amber split the queue head border uses (§60/§68): green = actually progressing. */
    private static final int BAR_RUNNING_COLOR = 0xFF80FF80;
    private static final int BAR_STALLED_COLOR = 0xFFFFD24A;

    /**
     * Session-only "hidden right now" toggle driven by {@link ModKeyMappings#TOGGLE_RESEARCH_HUD}.
     * Deliberately not persisted to the config file: the keybind is for temporarily getting the
     * corner back (a screenshot, a boss bar, a cutscene), while
     * {@code ResearchLibClientConfig#hudEnabled} is the durable "I never want this" setting. The
     * config wins - a player who turned the HUD off in the config cannot accidentally summon it with
     * a stray keypress.
     */
    private static boolean hiddenThisSession = false;

    /** §81: one-entry frame cache for the icon stack and the ellipsised title (see {@link #refreshCache}). */
    private ResourceLocation cachedNodeId;
    private String cachedTitleKey;
    private int cachedTextWidth = -1;
    private int cachedGeneration = -1;
    private ItemStack cachedIcon = ItemStack.EMPTY;
    private String cachedTitle = "";

    /** @return the new visibility state (true = the HUD will now be drawn). */
    public static boolean toggleVisibility() {
        hiddenThisSession = !hiddenThisSession;
        return !hiddenThisSession;
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (hiddenThisSession || !ResearchLibClientConfig.hudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        // Vanilla hides its own HUD for F1 and while the F3 debug overlay is up; a mod HUD that
        // stayed on screen through either would defeat the point of both. (The F1 case is normally
        // already handled for us - vanilla skips the whole gui render - but not when a screen is
        // open at the same time, so it is checked explicitly rather than assumed.)
        if (mc.options.hideGui || mc.options.renderDebug) {
            return;
        }
        // §81 (2026-10-31, 実機「研究中にツリー画面を開くとHUDが「ロック」「エディタ」
        // ボタンの下に潜り、どちらも判読不能」+ JEIのヘージ送りUIとも重なる):
        // nothing is drawn while any screen is open. The HUD answers "what is my research doing"
        // for a player who is NOT in a menu; every screen that could overlap it (the tree screen's
        // own header buttons, JEI's pager, any inventory) already shows that information or has
        // better uses for those pixels, and two unreadable layers are worse than one readable one.
        // Checked here rather than by narrowing the frame again: §80 widened it 118->132 for the
        // research name, so there is no width that both fits the name and dodges every other UI.
        if (mc.screen != null) {
            return;
        }
        ResourceLocation activeId = ClientResearchProgress.selectedNode();
        if (activeId == null) {
            return; // §60: an empty queue means nothing is being researched - draw nothing at all
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(activeId);
        if (node == null) {
            return; // queued id we have no synced definition for - nothing sensible to draw
        }

        // §81: resolved once per frame - it decides the frame height AND is the row's own text, so
        // asking ClientResearchEta twice would risk a height that disagrees with what gets drawn.
        Component status = ResearchLibClientConfig.hudShowEta() ? ClientResearchEta.statusLine(node.id()) : null;
        int height = status == null ? HEIGHT_TITLE_ONLY : HEIGHT_WITH_STATUS;

        // §81 (レビュー「offset_x/offset_y は -2000..2000 なのにクランプがない」): the
        // configured offset can no longer push the frame off screen, which looked exactly like a
        // broken "ON but nothing visible" HUD. The clamp keeps the whole frame on screen; a window
        // smaller than the frame clamps to 0 rather than to a negative upper bound.
        int x = Mth.clamp(anchorX(screenWidth) + ResearchLibClientConfig.hudOffsetX(),
                0, Math.max(0, screenWidth - WIDTH));
        int y = Mth.clamp(anchorY(screenHeight, height) + ResearchLibClientConfig.hudOffsetY(),
                0, Math.max(0, screenHeight - height));
        draw(graphics, mc.font, node, x, y, height, status);
    }

    private int anchorX(int screenWidth) {
        return switch (ResearchLibClientConfig.hudPosition()) {
            case TOP_LEFT, BOTTOM_LEFT -> SCREEN_MARGIN;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - WIDTH - SCREEN_MARGIN;
        };
    }

    private int anchorY(int screenHeight, int height) {
        return switch (ResearchLibClientConfig.hudPosition()) {
            case TOP_LEFT, TOP_RIGHT -> SCREEN_MARGIN;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenHeight - height - SCREEN_MARGIN;
        };
    }

    private void draw(GuiGraphics graphics, Font font, TreeSyncPacket.NodeEntry node, int x, int y,
                      int height, Component status) {
        graphics.fill(x, y, x + WIDTH, y + height, BACKGROUND_COLOR);
        graphics.fill(x, y, x + WIDTH, y + 1, BORDER_COLOR);
        graphics.fill(x, y + height - 1, x + WIDTH, y + height, BORDER_COLOR);
        graphics.fill(x, y, x + 1, y + height, BORDER_COLOR);
        graphics.fill(x + WIDTH - 1, y, x + WIDTH, y + height, BORDER_COLOR);

        // §79: two lines of text, not four. §69 (F-4)'s estimate doubles as the stall notice
        // ("稼働中の研究所なし"), which is the 原因 the standard allows a stopped machine to show
        // (§2「停止・異常のフィードバック」許容 2〜3); "Lv3 2 / 5" stays deleted.
        // §80: the research name is the first row again (user request) - it is what the player is
        // actually waiting on, and the status line below it says how that wait is going.
        int textX = x + PADDING + ICON_SIZE + 4;
        int textWidth = x + WIDTH - PADDING - textX;
        // §81 (レビュー「毎フレームのアロケーション」): the icon stack and the ellipsised title
        // are kept between frames. This is the HUD, so unlike a screen it allocates even while the
        // player is just walking around - a new ItemStack plus a Component#getString plus a
        // plainSubstrByWidth every frame, forever. Keyed on the node AND on its title key, so a
        // datapack reload that renames the research is still picked up.
        refreshCache(font, node, textWidth);
        graphics.renderItem(cachedIcon, x + PADDING, y + PADDING);
        if (!cachedTitle.isEmpty()) {
            graphics.drawString(font, cachedTitle, textX, y + PADDING, 0xFFFFFFFF);
        }
        if (status != null) {
            String text = GuiText.truncate(font, status.getString(), textWidth);
            if (!text.isEmpty()) {
                graphics.drawString(font, Component.literal(text).setStyle(status.getStyle()),
                        textX, y + PADDING + 10, 0xFFFFFFFF);
            }
        }

        int barX = x + PADDING;
        int barWidth = WIDTH - PADDING * 2;
        int barY = y + height - PADDING - BAR_HEIGHT;
        graphics.fill(barX, barY, barX + barWidth, barY + BAR_HEIGHT, BAR_TRACK_COLOR);
        double ratio = ClientResearchProgress.progressRatio(node);
        int filled = (int) Math.round(barWidth * Math.max(0, Math.min(1, ratio)));
        if (filled > 0) {
            boolean running = ClientResearchEta.activeMachines(node.id()) > 0;
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, running ? BAR_RUNNING_COLOR : BAR_STALLED_COLOR);
        }
    }

    /** §81: fills {@link #cachedIcon}/{@link #cachedTitle} when (and only when) what they describe
     * changed - the research, its title key, or the width the row has to fit. */
    private void refreshCache(Font font, TreeSyncPacket.NodeEntry node, int textWidth) {
        int generation = ClientResearchTreeData.generation();
        if (generation == cachedGeneration && node.id().equals(cachedNodeId)
                && node.title().equals(cachedTitleKey) && textWidth == cachedTextWidth) {
            return;
        }
        cachedGeneration = generation;
        cachedNodeId = node.id();
        cachedTitleKey = node.title();
        cachedTextWidth = textWidth;
        Item item = BuiltInRegistries.ITEM.get(node.icon());
        cachedIcon = new ItemStack(item);
        cachedTitle = GuiText.truncate(font, Component.translatable(node.title()).getString(), textWidth);
    }

    private ResearchHudOverlay() {
    }
}
