package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.block.ResearchBenchMenu;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.client.gui.MachineGuiContext;
import com.yuhhamu.researchlib.client.gui.MachineGuiHooks;
import com.yuhhamu.researchlib.core.gui.GuiLayout;
import net.minecraftforge.registries.ForgeRegistries;
import com.yuhhamu.researchlib.network.CrankBenchPacket;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.client.ui.IconGridCell;
import com.yuhhamu.researchlib.core.data.ResearchLevels;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The research bench GUI (design doc §6.12; §43 added the selected-node info panel; §44 tried a
 * whole-texture vanilla background with the slot in its own row under the title; §46 replaces both
 * with a per-slot vanilla bevel and folds everything - icon/title, the pack-input slot, the QTE bar,
 * the crank button, the cost/warning text, and the cycle progress bar - into one fixed-height
 * "machine header" at the top, after explicit user feedback that §44 produced a flat panel with no
 * distinguishable slots and a detached bottom info box; see design doc §46).
 *
 * <p>Processing is automatic while the GUI is open (see {@code ResearchBenchBlockEntity#tickServer})
 * - the crank button is repurposed as the hit-timing input for the periodic "crank timing challenge"
 * QTE: every few seconds a horizontal bar with a green hit zone appears ({@link ClientBenchQteState},
 * driven by {@code StartBenchQtePacket}), and clicking the crank button while the moving indicator is
 * inside the hit zone grants a temporary 1.5x processing speed boost. Clicking while no QTE is active
 * does nothing server-side.</p>
 */
public class ResearchBenchScreen extends AbstractContainerScreen<ResearchBenchMenu> {

    /** §46 (was a whole-panel blit in §44): a single vanilla "empty slot" cell cut from
     * generic_54.png, stamped once per real slot instead of blitting the whole 9-wide grid image -
     * see design doc §46. */
    private static final ResourceLocation CONTAINER_BACKGROUND = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final int SLOT_BG_U = 7;
    private static final int SLOT_BG_V = 17;
    private static final int SLOT_SIZE = 18;

    /** §46: local (topPos-relative) Y of the selected-node icon/title row, at the top of the header.
     * §79: 20 -> 24. The card is drawn 8px above this line, and at 20 its top edge ran into the
     * window title once the header got short enough for the two to meet. */
    private static final int NODE_ROW_Y = 24;
    private static final int QTE_BAR_X = 8;
    private static final int QTE_BAR_Y = 38;
    private static final int QTE_BAR_HEIGHT = 8;
    /** §79: the QTE button sits on the progress bar's row, right-aligned, instead of owning a row
     * of its own - nothing reserves vertical space for a control that is on screen a few seconds at
     * a time. */
    private static final int CRANK_BUTTON_X = 120;
    private static final int CRANK_BUTTON_Y = 46;
    private static final int CRANK_BUTTON_WIDTH = 48;
    private static final int CRANK_BUTTON_HEIGHT = 16;
    /** §79: local Y of the one remaining bar - the shared research progress (§74). */
    private static final int PROGRESS_BAR_Y = 50;
    /** §81 (レビュー「進捗バー内のパーセント文字が1pxバーの外に出る」): 8 -> 10px. A glyph
     * box is 8px tall, so an 8px bar could not hold the percentage and its own two border pixels -
     * the text ran edge to edge and over the bottom border. At 10 the interior is 8px and the text
     * is drawn at {@code barY + 1}, inside it. The row still ends at local y 60, clear of the
     * header's 66px and of the QTE button's 46..62. */
    private static final int PROGRESS_BAR_HEIGHT = 10;
    /** §46: local Y of the multi-pack warning band. §79 moved it onto the bar's row: it replaces the
     * bar rather than sitting under it, since a bench that cannot run the research has no progress
     * to show. */
    private static final int CONTENT_Y = PROGRESS_BAR_Y;

    /** §81: size of the "?" help chip (see {@link #renderHelpChip}). */
    private static final int HELP_CHIP_SIZE = 9;

    /**
     * §75 (2026-09-28, ユーザー要望「クランクではなくQTEに統一、"回す"は"Space"のボタンに変更し、
     * QTE時のみ表示されるようにしてください、Spaceキーで反応するようにしてください」): the button is
     * now the QTE's own input, not a general-purpose crank. It is hidden whenever no timing window
     * is on screen, reads "Space", and the Space key does exactly what clicking it does.
     *
     * <p>Nothing changed server-side: {@code CrankBenchPacket} already scored only during a window
     * and was already a no-op outside one, so "unify on the QTE" is entirely a matter of not
     * offering the input when it cannot do anything.</p>
     */
    private Button crankButton;
    private int qteBarX;
    private int qteBarY;
    private int qteBarWidth;
    private boolean helpChipHovered;

    /** §81: see {@link #refreshNodeCache}. */
    private ResourceLocation cacheNodeId;
    private String cacheTitleKey;
    /** §81: {@link ClientResearchTreeData#generation()} the cache was built from - a resync while
     * the GUI is open must not keep serving the previous tree's pack icons. */
    private int cacheGeneration = -1;
    private String cacheTitle = "";
    private ItemStack cacheCardIcon = ItemStack.EMPTY;
    private List<IconGridCell.CornerBadge> cacheBadges = List.of();
    private List<ItemStack> cachePackIcons = List.of();

    private Item[] slotItems = new Item[0];
    private Item[] genericItems = new Item[0];
    private boolean slotItemsResolved;
    private int slotItemsGeneration = -1;
    private final MachineGuiContext ctx;

    public ResearchBenchScreen(ResearchBenchMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(menu.blockEntity().getBlockState().getBlock());
        this.ctx = new MachineGuiContext(blockId == null ? new ResourceLocation("research_lib", "research_bench") : blockId,
                "bench", menu.layout());
        this.imageWidth = menu.imageWidth();
        // §81 (2026-10-31, レビュー「研究台の imageHeight が Menu のスロット配置より10px過大」):
        // the menu owns the layout arithmetic, so this cannot drift from where the slots are. The
        // screen's own copy still added the「インベントリ」label's 10px row that §79 deleted
        // from the menu (165 vs the real 155), which left dead space at the bottom and - because
        // AbstractContainerScreen centres by (height - imageHeight) / 2 - shifted the whole GUI 5px
        // above true centre. Same fix §74.2 applied to the lab screen.
        this.imageHeight = menu.imageHeight();
    }

    @Override
    protected void init() {
        super.init();
        GuiLayout.Rect r = crankRect();
        crankButton = addRenderableWidget(Button.builder(Component.translatable("gui.research_lib.qte_key"), b -> crank())
                .bounds(leftPos + r.x(), topPos + r.y(), r.w(), r.h())
                .build());
        crankButton.visible = false; // §75: shown only while a QTE is on screen (see #render)
    }

    /**
     * 2026-09-11 (実機検証 FAIL「クランクでの加速が行えない」): the click now carries the client's own
     * {@code gameTime}. The server judges the hit against that tick instead of against the tick the
     * packet happened to arrive on, which is what made a sub-second hit zone reachable at all off a
     * LAN - see {@code CrankBenchPacket} / {@code ResearchBenchBlockEntity#attemptQteHit}.
     */
    private void crank() {
        long clientGameTime = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
        // §93: sent on the server's clock - see ClientBenchQteState#toServerTime.
        NetworkHandler.CHANNEL.sendToServer(new CrankBenchPacket(ClientBenchQteState.toServerTime(clientGameTime)));
    }

    private GuiLayout.Rect crankRect() {
        return ctx.part("qte_button", CRANK_BUTTON_X, menu.crankY(), CRANK_BUTTON_WIDTH, CRANK_BUTTON_HEIGHT);
    }

    private GuiLayout.Rect progressRect() {
        return ctx.part("progress_bar", 8, menu.progressBarY(), imageWidth - 16, PROGRESS_BAR_HEIGHT);
    }

    private void fillContext(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ctx.beginFrame(graphics, leftPos, topPos, imageWidth, imageHeight, mouseX, mouseY, partialTick);
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        TreeSyncPacket.NodeEntry node = selected == null ? null : ClientResearchTreeData.node(selected);
        ctx.node = node == null ? null : node.id();
        ctx.nodeTitle = node == null ? null : Component.translatable(node.title());
        ctx.level = node == null ? 0 : ClientResearchProgress.currentLevel(node);
        ctx.progress = node == null ? 0 : overallProgress(node);
        ctx.cycle = menu.blockEntity().cyclePermille() / 1000.0;
        ctx.boosting = menu.blockEntity().clientSpeedBoost();
        ctx.qte = qteOnScreen();
        ctx.runnable = node == null || runnableHere(node);
        var state = menu.blockEntity().getBlockState();
        ctx.active = state.hasProperty(ResearchBenchBlock.ACTIVE) && state.getValue(ResearchBenchBlock.ACTIVE);
    }

    private boolean runnableHere(TreeSyncPacket.NodeEntry node) {
        return node.scienceCost().isEmpty()
                || menu.blockEntity().packSlots().acceptedIds().containsAll(node.scienceCost().get().packs());
    }

    private void drawPanel(GuiGraphics graphics, int x, int y) {
        GuiLayout layout = menu.layout();
        if (layout.background() != null) {
            graphics.blit(layout.background(), x, y, 0, 0, imageWidth, imageHeight, layout.textureWidth(), layout.textureHeight());
            return;
        }
        drawBevelPanel(graphics, x, y, x + imageWidth, y + imageHeight);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        fillContext(graphics, mouseX, mouseY, partialTick);
        ctx.phase = "background";
        MachineGuiHooks.get().draw(ctx);
        if (ctx.drawn("panel")) {
            drawPanel(graphics, x, y);
        }
        if (ctx.drawn("slot_backgrounds")) {
            renderSlotBackgrounds(graphics, x, y);
        }
        renderPackSlotGhost(graphics, x, y);
        // §76: the QTE bar/status are NOT drawn here any more. renderBg runs before the slots, the
        // slot items (GuiGraphics#renderItem pushes to z=150) and renderMachineHeader's node card,
        // so a bar drawn at this point ends up *behind* the card - the 実機検証 FAIL
        // 「QTEが裏に回っている」. They are drawn from #render instead, on top of everything.
        renderMachineHeader(graphics, x, y);
    }

    /** §44: draws a vanilla-style pseudo-bevel panel (light gray fill + light top/left highlight +
     * dark bottom/right shadow). §46 now uses this for the whole GUI panel (was only the appended
     * info band in §44), since the per-slot backgrounds (see {@link #renderSlotBackgrounds}) supply
     * the slot-specific bevels instead of a whole-texture blit. */
    private void drawBevelPanel(GuiGraphics graphics, int x1, int y1, int x2, int y2) {
        graphics.fill(x1, y1, x2, y2, ctx.color("panel", 0xFFC6C6C6));
        graphics.fill(x1, y1, x2, y1 + 1, 0xFFFFFFFF);
        graphics.fill(x1, y1, x1 + 1, y2, 0xFFFFFFFF);
        graphics.fill(x1, y2 - 1, x2, y2, 0xFF555555);
        graphics.fill(x2 - 1, y1, x2, y2, 0xFF555555);
    }

    /** §46: stamps a vanilla empty-slot cell under every real slot (the pack-input slot + player
     * inventory + hotbar) instead of blitting the whole grid texture - see class doc. */
    private void renderSlotBackgrounds(GuiGraphics graphics, int x, int y) {
        for (var slot : menu.slots) {
            graphics.blit(CONTAINER_BACKGROUND, x + slot.x - 1, y + slot.y - 1, SLOT_BG_U, SLOT_BG_V, SLOT_SIZE, SLOT_SIZE);
        }
    }

    /**
     * The timing bar. 2026-09-11 (実機検証 FAIL「事前予告なしに出てくるため達成が困難」): it now has a
     * <b>telegraph phase</b> - for {@code leadTicks} ticks before the scoreable window opens the bar
     * is already drawn with its hit zone shown dark green, a countdown bar under it drains toward
     * zero, and the indicator sits blinking at the left edge waiting to start. Only once the window
     * actually opens does the hit zone turn bright green and the indicator start sweeping, which is
     * also the only phase in which a click can score (the server enforces that, not this).
     */
    private void renderQteBar(GuiGraphics graphics, float partialTick) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        if (!qteForThisBench()) {
            return; // §81: the running challenge belongs to a different bench - see #qteForThisBench
        }
        long gameTime = minecraft.level.getGameTime();
        boolean telegraph = ClientBenchQteState.isTelegraph(gameTime);
        boolean active = ClientBenchQteState.isActive(gameTime);
        if (!telegraph && !active) {
            return;
        }
        // §76: the selected-node card (IconGridCell, 32px) occupies local x 8..40 on this same row,
        // so a full-width bar and the card necessarily overlap. Now that the bar is drawn on top
        // (see #render) that would hide the card's bottom edge, so the bar simply starts to the
        // right of the card instead - nothing covers anything.
        if (!ctx.drawn("qte_bar")) {
            return;
        }
        boolean cardShown = ClientResearchProgress.selectedNode() != null;
        int barLeft = cardShown ? QTE_BAR_X + IconGridCell.SIZE + 4 : QTE_BAR_X;
        GuiLayout.Rect bar = ctx.part("qte_bar", barLeft, menu.qteBarY(), imageWidth - barLeft - QTE_BAR_X, QTE_BAR_HEIGHT);
        int barX = leftPos + bar.x();
        int barY = topPos + bar.y();
        int barWidth = bar.w();
        qteBarX = barX;
        qteBarY = barY;
        qteBarWidth = barWidth;
        graphics.fill(barX, barY, barX + barWidth, barY + QTE_BAR_HEIGHT, 0xFF1E1E1E);
        int displayTicks = Math.max(1, ClientBenchQteState.displayTicks());
        int hitStartX = barX + Math.round(barWidth * (ClientBenchQteState.hitStartTick() / (float) displayTicks));
        int hitEndX = barX + Math.round(barWidth * (ClientBenchQteState.hitEndTick() / (float) displayTicks));
        // Dark green while the challenge is only announced, bright green once it can be hit - so the
        // player can already see *where* to aim during the lead-in without it looking live.
        graphics.fill(hitStartX, barY, hitEndX, barY + QTE_BAR_HEIGHT, active ? 0xFF33CC33 : 0xFF1E5E1E);
        if (active) {
            float frac = ClientBenchQteState.progress(gameTime, partialTick);
            int indicatorX = barX + Math.round(barWidth * frac);
            graphics.fill(indicatorX - 1, barY - 2, indicatorX + 1, barY + QTE_BAR_HEIGHT + 2, 0xFFFFFFFF);
            return;
        }
        // Lead-in: a draining amber bar directly under the track (the "it is coming" cue) plus the
        // indicator parked at the start line, blinking so it reads as "not running yet".
        float lead = ClientBenchQteState.telegraphProgress(gameTime, partialTick);
        int remainingWidth = Math.max(0, Math.round(barWidth * (1.0F - lead)));
        graphics.fill(barX, barY + QTE_BAR_HEIGHT + 1, barX + remainingWidth, barY + QTE_BAR_HEIGHT + 3, 0xFFFFAA00);
        if ((gameTime / 3) % 2 == 0) {
            graphics.fill(barX - 1, barY - 2, barX + 1, barY + QTE_BAR_HEIGHT + 2, 0xFFFFFFAA);
        }
    }

    /**
     * 2026-09-11: the one-line QTE status drawn in the timing bar's own row - the countdown while the
     * challenge is being telegraphed, the server's 成功/ミス verdict for ~1.5s after a click
     * ({@code BenchQteResultPacket}), and otherwise "加速中" whenever the speed boost is in effect.
     *
     * <p>This is the other half of the「クランクでの加速が行えない」fix: even when a hit did register,
     * nothing on screen said so - the boost only showed up as a slightly faster progress bar - so a
     * successful crank was indistinguishable from a dead button. The boost state is read off the
     * block entity's own client mirror ({@code clientSpeedBoost}, already synced through the block
     * update tag for the renderer), so it needs no packet of its own.</p>
     */
    private void renderQteStatus(GuiGraphics graphics) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        // §81: the QTE-derived rows are this bench's only when the challenge is bound to it; the
        // boost row below is read off THIS block entity and is always its own, so it is not gated.
        boolean mine = qteForThisBench();
        boolean barShown = mine && ClientBenchQteState.isVisible(gameTime);
        Component line = null;
        int brightColor = 0xFFFFFFFF;
        int darkColor = 0xFF404040;
        if (mine && ClientBenchQteState.resultVisible()) {
            boolean hit = ClientBenchQteState.lastResultHit();
            line = Component.translatable(hit ? "gui.research_lib.bench.qte_hit" : "gui.research_lib.bench.qte_miss");
            brightColor = hit ? 0xFF88FF88 : 0xFFFF9999;
            darkColor = hit ? 0xFF1F6F1F : 0xFF9F2020;
        } else if (mine && ClientBenchQteState.isTelegraph(gameTime)) {
            line = Component.translatable("gui.research_lib.bench.qte_incoming", ClientBenchQteState.countdownSeconds(gameTime));
            brightColor = 0xFFFFD24A;
            darkColor = 0xFF8A5A00;
        } else if (menu.blockEntity().clientSpeedBoost()) {
            line = Component.translatable("gui.research_lib.bench.boost_active");
            brightColor = 0xFF88FF88;
            darkColor = 0xFF1F6F1F;
        }
        if (line == null || !ctx.drawn("qte_status")) {
            return;
        }
        // §81 (2026-10-31, 実機「QTE文言がバー中央でなくパネル中央に置かれる」): centred on the
        // BAR, which is the thing the text labels, not on the panel. With the research card shown
        // the bar runs local x 44..168 (centre 106) while the panel's centre is 88, so the status
        // sat 18px to the left of the bar it belongs to. qteBarX/qteBarWidth are refreshed by
        // #renderQteBar earlier in the same frame, and barShown is exactly the condition under
        // which it refreshed them; with no bar on screen the panel centre is still right.
        int textX = barShown
                ? qteBarX + Math.max(0, (qteBarWidth - font.width(line)) / 2)
                : leftPos + (imageWidth - font.width(line)) / 2;
        // Drawn over the dark bar when one is on screen (bright + shadow), directly on the light
        // vanilla panel otherwise (dark, no shadow) - one row either way, so nothing below shifts.
        int textY = barShown ? qteBarY : topPos + ctx.part("qte_bar", 0, menu.qteBarY(), 0, 0).y();
        graphics.drawString(font, line, textX, textY, barShown ? brightColor : darkColor, barShown);
    }

    /** Draws a highlight outline around the crank button while a QTE is on screen. 2026-09-11: amber
     * during the telegraph ("get ready"), bright yellow once the window can actually be hit. */
    private void renderCrankHighlight(GuiGraphics graphics) {
        if (minecraft == null) {
            return;
        }
        if (minecraft.level == null) {
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        boolean active = ClientBenchQteState.isActive(gameTime);
        if (!active && !ClientBenchQteState.isTelegraph(gameTime)) {
            return;
        }
        if (!crankButton.visible) {
            return;
        }
        int x = crankButton.getX() - 2;
        int y = crankButton.getY() - 2;
        int w = crankButton.getWidth() + 4;
        int h = crankButton.getHeight() + 4;
        int color = active ? 0xFFFFFF33 : 0xFFFFAA00;
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y, x + 1, y + h, color);
        graphics.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** §6.12 QTE: hover hint over the timing bar while a window is active. */
    private void renderQteTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        if (!qteOnScreen()) {
            return; // §81: includes the "is this bench's challenge" test - see #qteForThisBench
        }
        if (mouseX < qteBarX || mouseX >= qteBarX + qteBarWidth) {
            return;
        }
        if (mouseY < qteBarY || mouseY >= qteBarY + QTE_BAR_HEIGHT || !ctx.drawn("qte_bar")) {
            return;
        }
        graphics.renderTooltip(font, Component.translatable("research_lib.bench.qte_hint"), mouseX, mouseY);
    }

    /** §75: Space is the QTE input. Handled before {@code super} so no inventory keybind can eat it,
     * and only while a window is on screen - outside one it falls through to the normal handling. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft != null && minecraft.level != null) {
            ClientBenchQteState.rebase(minecraft.level.getGameTime()); // §93
            ClientBenchQteState.claimIfUnbound(benchPos(), minecraft.level.getGameTime());
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE && qteOnScreen()) {
            crank();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** §75: is a timing window (or its telegraph) currently being shown? */
    private boolean qteOnScreen() {
        return minecraft != null && minecraft.level != null && qteForThisBench()
                && ClientBenchQteState.isVisible(minecraft.level.getGameTime());
    }

    /**
     * §81 (2026-10-31, レビュー「QTE状態がブロックエンティティ単位でなくグローバル static」):
     * is the challenge {@link ClientBenchQteState} currently holds the one for THIS bench?
     *
     * <p>Every field of that class is static, so with bench A mid-challenge, Escaping and opening
     * bench B drew A's timing bar on B's screen - and Space went to B, where the server has no open
     * window, so it always scored a miss. {@code StartBenchQtePacket} carries no position (it is not
     * this change set's file to alter), so a new challenge starts unowned and this screen claims it
     * for its own bench from {@link #render}/{@link #keyPressed}
     * ({@code ClientBenchQteState#claimIfUnbound}); this asks whether the claim is ours.</p>
     */
    private boolean qteForThisBench() {
        return ClientBenchQteState.isFor(benchPos());
    }

    /** §81: the bench this screen is open on - {@link ClientBenchQteState} binds a challenge to it. */
    public BlockPos benchPos() {
        return menu.blockEntity().getBlockPos();
    }

    /** §81: closing the bench ends any challenge this client still believed was on screen, so a
     * stale window can never be drawn into the next bench's GUI (or scored against it). */
    @Override
    public void removed() {
        super.removed();
        ClientBenchQteState.reset();
        MachineGuiHooks.get().closed(ctx);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // §81: a challenge that arrived while this GUI was open belongs to THIS bench - claimed
        // here, before anything reads the binding, so the bar is never a frame late. See
        // ClientBenchQteState#targetPos for why the state cannot work this out for itself.
        if (minecraft != null && minecraft.level != null) {
            ClientBenchQteState.rebase(minecraft.level.getGameTime()); // §93
            ClientBenchQteState.claimIfUnbound(benchPos(), minecraft.level.getGameTime());
        }
        // §75: the button exists only for the QTE, so it appears with the QTE and goes away with it.
        crankButton.visible = qteOnScreen() && ctx.drawn("qte_button");
        super.render(graphics, mouseX, mouseY, partialTick);
        // §76: drawn after super.render and lifted above the item layer (z=150) so neither the
        // selected-node card nor the pack slot's item/count can cover the timing bar.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        try {
            renderQteBar(graphics, partialTick);
            renderQteStatus(graphics);
        } finally {
            graphics.pose().popPose();
        }
        renderCrankHighlight(graphics);
        renderHelpChip(graphics, mouseX, mouseY);
        ctx.graphics = graphics;
        ctx.phase = "foreground";
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        MachineGuiHooks.get().draw(ctx);
        graphics.pose().popPose();
        renderTooltip(graphics, mouseX, mouseY);
        List<Component> scripted = new ArrayList<>();
        MachineGuiHooks.get().tooltip(ctx, scripted);
        if (!scripted.isEmpty()) {
            graphics.renderComponentTooltip(font, scripted, mouseX, mouseY);
            return;
        }
        renderQteTooltip(graphics, mouseX, mouseY);
        renderNodeInfoTooltip(graphics, mouseX, mouseY);
        if (helpChipHovered) {
            graphics.renderComponentTooltip(font, helpLines(), mouseX, mouseY);
        }
    }

    /** §79 (gui-standards.md §4 #7「タイトルのみ」): window title only. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (ctx.drawn("title")) {
            GuiLayout.Rect r = ctx.part("title", 8, 6, 0, 9);
            graphics.drawString(font, title, r.x(), r.y(), ctx.color("title", 0x404040), false);
        }
    }

    /**
     * §81 (2026-10-31, 実機レビュー「研究台のパックスロットが空のとき、何を入れるのか
     * 全く分からない」): a faded silhouette of the pack this bench accepts, in its empty slot.
     *
     * <p>The reviewer running the bench could not tell why no QTE ever started until they read
     * {@code srv caps} - the slot was an anonymous grey square. gui-standards.md §2 rules out
     * explaining that in text (「許されるのは名称のみ」), so this says it the way §75 already
     * says it on the lab's required pack slots: the item itself, washed out.</p>
     */
    private void renderPackSlotGhost(GuiGraphics graphics, int x, int y) {
        refreshSlotItems();
        java.util.Set<Item> required = requiredItems();
        for (int i = 0; i < menu.packSlotCount(); i++) {
            var slot = menu.getSlot(i);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            boolean generic = menu.blockEntity().packSlots().isGeneric(i);
            Item accepted = generic ? cyclingGenericItem() : (i < slotItems.length ? slotItems[i] : null);
            if (slot.getItem().isEmpty() && accepted != null && ctx.drawn("pack_ghosts")) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 100);
                graphics.renderFakeItem(new ItemStack(accepted), sx + 1, sy + 1);
                graphics.pose().popPose();
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 300);
                graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xA8C6C6C6);
                graphics.pose().popPose();
            }
            if (menu.packSlotCount() <= 1 || required.isEmpty() || !ctx.drawn("pack_outlines")) {
                continue;
            }
            boolean present = !slot.getItem().isEmpty();
            if (generic) {
                if (present && required.contains(slot.getItem().getItem())) {
                    drawOutline(graphics, sx, sy, 0xFF55CC55);
                }
            } else if (accepted != null && required.contains(accepted)) {
                drawOutline(graphics, sx, sy, present ? 0xFF55CC55 : 0xFFCC5555);
            }
        }
    }

    private void drawOutline(GuiGraphics graphics, int bx, int by, int color) {
        graphics.fill(bx, by, bx + SLOT_SIZE, by + 1, color);
        graphics.fill(bx, by + SLOT_SIZE - 1, bx + SLOT_SIZE, by + SLOT_SIZE, color);
        graphics.fill(bx, by, bx + 1, by + SLOT_SIZE, color);
        graphics.fill(bx + SLOT_SIZE - 1, by, bx + SLOT_SIZE, by + SLOT_SIZE, color);
    }

    private java.util.Set<Item> requiredItems() {
        java.util.Set<Item> items = new java.util.HashSet<>();
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        TreeSyncPacket.NodeEntry node = selected == null ? null : ClientResearchTreeData.node(selected);
        if (node == null || node.scienceCost().isEmpty()) {
            return items;
        }
        for (ResourceLocation packId : node.scienceCost().get().packs()) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(packId);
            if (conversion != null && conversion.item().isPresent()) {
                items.add(BuiltInRegistries.ITEM.get(conversion.item().get()));
            }
        }
        return items;
    }

    private Item cyclingGenericItem() {
        if (genericItems.length == 0) {
            return null;
        }
        long t = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() / 20L : 0L;
        return genericItems[(int) (t % genericItems.length)];
    }

    private void refreshSlotItems() {
        int generation = ClientResearchTreeData.generation();
        if (slotItemsResolved && generation == slotItemsGeneration) {
            return;
        }
        slotItemsGeneration = generation;
        var packSlots = menu.blockEntity().packSlots();
        Item[] items = new Item[packSlots.size()];
        boolean complete = true;
        for (int i = 0; i < items.length; i++) {
            ResourceLocation id = packSlots.dedicatedConversion(i);
            if (id == null) {
                continue;
            }
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(id);
            if (conversion == null) {
                complete = false;
                continue;
            }
            items[i] = conversion.item().map(BuiltInRegistries.ITEM::get).orElse(null);
        }
        List<Item> generic = new ArrayList<>();
        for (ResourceLocation id : packSlots.acceptedIds()) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(id);
            if (conversion == null) {
                complete = false;
                continue;
            }
            conversion.item().ifPresent(itemId -> generic.add(BuiltInRegistries.ITEM.get(itemId)));
        }
        slotItems = items;
        genericItems = generic.toArray(new Item[0]);
        slotItemsResolved = complete;
    }

    /** §81: bounds of the help chip, in the title row's right-hand corner (local x 159..168,
     * y 5..14). The pack slot's own cell starts at local y 17, so the two never meet. */
    private int[] helpChipRect() {
        GuiLayout.Rect r = ctx.part("help", imageWidth - 8 - HELP_CHIP_SIZE, 5, HELP_CHIP_SIZE, HELP_CHIP_SIZE);
        return new int[]{leftPos + r.x(), topPos + r.y(), r.w(), r.h()};
    }

    /** §81 (gui-standards.md §2「初見向けの案内 = 2「？ボタンのみ」」, 早見表「必ず入れる」):
     * the bench's "?" chip. Only the tree screen had one, which the standard reads as 不足. */
    private void renderHelpChip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!ctx.drawn("help")) {
            helpChipHovered = false;
            return;
        }
        int[] rect = helpChipRect();
        helpChipHovered = within(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3]);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3],
                helpChipHovered ? 0xFF8B8B8B : 0xFF6E6E6E);
        graphics.drawString(font, "?", rect[0] + Math.max(0, (rect[2] - font.width("?")) / 2), rect[1] + 1,
                helpChipHovered ? 0xFFFFFFFF : 0xFFE8E8E8, false);
        graphics.pose().popPose();
    }

    /** §81: what the chip says - the two things this machine's own UI cannot say for itself. */
    private List<Component> helpLines() {
        return List.of(
                Component.translatable("gui.research_lib.bench_help.title"),
                Component.translatable("gui.research_lib.bench_help.pack").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.bench_help.qte").withStyle(ChatFormatting.GRAY));
    }

    /** §46: the consolidated top header - selected node icon/title, the pack-input slot (see
     * {@link ResearchBenchMenu}), the QTE bar/crank button, an improved multi-pack warning, and
     * (science mode only) the cycle progress bar + completed-cycle count. Was an appended band below
     * the player inventory in §43/§44; folding it up here puts the whole machine's UI in one place
     * per user request (design doc §46). */
    private void renderMachineHeader(GuiGraphics graphics, int x, int y) {
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        GuiLayout.Rect noSel = ctx.part("no_selection", 8, NODE_ROW_Y, 0, 9);
        if (selected == null) {
            // §79: the empty state keeps its one line - gui-standards.md §4 #6 puts「一言のみ」at
            // 適切 and「なし」at 不足, so this is the one caption that must NOT be deleted.
            if (ctx.drawn("no_selection")) {
                graphics.drawString(font, Component.translatable("research_lib.bench.no_selection"), x + noSel.x(), y + noSel.y(),
                        ctx.color("no_selection", 0x707070), false);
            }
            return;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(selected);
        if (node == null) {
            // §81 (レビュー「selectedNode() != null だが node(...) == null のときヘッダが真っ白」):
            // a research IS selected, its definition just has not arrived yet (the usual case is the
            // first second after joining, when the progress packet beats the tree packet). Returning
            // silently left 66px of blank panel with no card, no title and no caption - which
            // gui-standards.md §4 #6 scores as 不足, not as restraint. One line, like the true empty
            // state above, and a different one because "nothing selected" would be a lie here.
            graphics.drawString(font, Component.translatable("research_lib.bench.syncing"),
                    x + noSel.x(), y + noSel.y(), 0x707070, false);
            return;
        }

        // §74.2: the bench shows the SAME research card the lab and the tree screen do, so "what am
        // I cranking for" reads identically wherever the player is.
        // §81 (レビュー「毎フレームのアロケーション」): the badge list, the pack-icon list, the
        // icon stacks and the ellipsised title are all keyed on the node and rebuilt only when it
        // changes - this method used to allocate two ArrayLists, 1 + packs ItemStacks and a
        // translated String on every frame the GUI was open.
        refreshNodeCache(node);
        String levelText = node.levels().isPresent()
                ? String.valueOf(ClientResearchProgress.currentLevel(node)) : null;
        GuiLayout.Rect card = ctx.part("card", 8, NODE_ROW_Y - 8, IconGridCell.SIZE, IconGridCell.SIZE);
        if (ctx.drawn("card")) {
            IconGridCell.draw(graphics, font, cacheCardIcon, x + card.x(), y + card.y(), card.w(),
                    0xFF2B2B2B, List.of(new IconGridCell.Border(0xFF8B8B8B, 1)), null, false,
                    cacheBadges, 0, 0, levelText, cachePackIcons);
        }
        // §79 (gui-standards.md §2「常時表示する情報量 = 2 基本」): the cost line, the「◯秒 / ◯秒」
        // line and the cycle counter used to be printed here - five rows for one machine. The card
        // plus one bar is what「基本」means for a machine, so those are deleted. They are not moved
        // into a hover either: the same section allows a tooltip to carry 名称のみ.
        // §80 (ユーザー要望「研究機械に、研究中のノードのタイトルを表示して」): the name itself is
        // back, on the card's own row rather than a row of its own, so the header does not grow.
        // It sits above QTE_BAR_Y, so the timing bar - which starts to the right of the card - never
        // has to share the row with it, and it stops short of the science-pack slot, which is on
        // this same row at the panel's right edge (the slot's own x is read from the menu rather
        // than hardcoded, so moving the slot cannot silently put the name underneath it again).
        GuiLayout.Rect titleRow = ctx.part("research_title", 8 + IconGridCell.SIZE + 4, NODE_ROW_Y,
                menu.titleRight() - (8 + IconGridCell.SIZE + 4), 9);
        if (ctx.drawn("research_title")) {
            graphics.drawString(font, GuiText.truncate(font, cacheTitle, Math.max(0, titleRow.w())),
                    x + titleRow.x(), y + titleRow.y(), ctx.color("research_title", 0x404040), false);
        }

        if (node.scienceCost().isEmpty()) {
            return;
        }

        if (!runnableHere(node)) {
            // §42/§43: the bench structurally supports only single-pack nodes (§6.12).
            // §79 (gui-standards.md §2「停止・異常のフィードバック = 2 色/アイコンのみ」, 早見表
            // 「あってもよい: 異常のホバー原因」): the three wrapped lines of explanation become a red
            // band with no text at all. The band is the 色 that says something is wrong; the sentence
            // is what the player gets on hover, which is the furthest the standard goes.
            // §81 (2026-10-31, 実機「赤帯がクランクボタンに潜る」): the band takes the same width
            // the progress bar it replaces does. It was the only thing on this row still drawn full
            // width (local x 8..168), so during a QTE the button at 120..168 covered its right 48px
            // - the色 that is supposed to be the whole warning. progressBarWidth() yields 108 while
            // the button is up (local 8..116, a 4px gap before it) and 160 otherwise.
            if (ctx.drawn("unsupported_band")) {
                GuiLayout.Rect pr = progressRect();
                int bandTop = y + pr.y();
                int bandWidth = progressBarWidth();
                graphics.fill(x + pr.x(), bandTop, x + pr.x() + bandWidth, bandTop + pr.h(), 0xFF8B2020);
                graphics.fill(x + pr.x() + 1, bandTop + 1, x + pr.x() + bandWidth - 1, bandTop + pr.h() - 1,
                        ctx.color("unsupported_band", 0xFFCC3333));
            }
            return;
        }

        // §74: the bench reads the same SHARED work pool a research lab does, so a bench and a lab
        // pointed at one research fill one bar together.
        GuiLayout.Rect pr = progressRect();
        int barX = x + pr.x();
        int barWidth = progressBarWidth();
        int barY = y + pr.y();
        double overall = overallProgress(node);
        if (ctx.drawn("progress_bar")) {
            graphics.fill(barX, barY, barX + barWidth, barY + pr.h(), ctx.color("bar_background", 0xFF1E1E1E));
            int filled = (int) Math.round((barWidth - 2) * overall);
            if (filled > 0) {
                graphics.fill(barX + 1, barY + 1, barX + 1 + filled, barY + pr.h() - 1, ctx.color("progress_bar", 0xFF44CC44));
            }
        }
        if (ctx.drawn("progress_percent")) {
            String percent = Math.round(overall * 100) + "%";
            // §81: barY + 1 is the track's inner top edge, so the 8px glyph box lands inside the 10px
            // bar instead of sitting on its borders.
            graphics.drawString(font, percent, barX + Math.max(0, (barWidth - font.width(percent)) / 2),
                    barY + 1, ctx.color("progress_percent", 0xFFFFFFFF), false);
        }
    }

    /**
     * §81: the node-keyed frame cache behind the header (see {@link #renderMachineHeader}). The
     * badge list, the pack icons, the card's ItemStack and the untruncated title all depend on the
     * node alone; only the ellipsis is re-applied per frame, because the row's width depends on the
     * pack slot's position rather than on the node.
     */
    private void refreshNodeCache(TreeSyncPacket.NodeEntry node) {
        int generation = ClientResearchTreeData.generation();
        if (generation == cacheGeneration && node.id().equals(cacheNodeId) && node.title().equals(cacheTitleKey)) {
            return;
        }
        cacheGeneration = generation;
        cacheNodeId = node.id();
        cacheTitleKey = node.title();
        cacheTitle = Component.translatable(node.title()).getString();
        Item icon = BuiltInRegistries.ITEM.get(node.icon());
        cacheCardIcon = new ItemStack(icon);
        List<IconGridCell.CornerBadge> badges = new ArrayList<>();
        if (node.levels().map(ResearchLevels::infinite).orElse(false)) {
            badges.add(new IconGridCell.CornerBadge("\u221E", 0xFFFFFFFF, 0xFF2060C0));
        }
        cacheBadges = List.copyOf(badges);
        List<ItemStack> packIcons = new ArrayList<>();
        if (node.scienceCost().isPresent()) {
            for (ResourceLocation packId : node.scienceCost().get().packs()) {
                TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(packId);
                if (conversion != null && conversion.item().isPresent()) {
                    packIcons.add(new ItemStack(BuiltInRegistries.ITEM.get(conversion.item().get())));
                }
            }
        }
        cachePackIcons = List.copyOf(packIcons);
    }

    /** §79: the bar yields its right-hand end to the QTE button while that button is on screen, so
     * the two never need a row each. */
    private int progressBarWidth() {
        GuiLayout.Rect pr = progressRect();
        GuiLayout.Rect cr = crankRect();
        boolean overlaps = qteOnScreen() && ctx.drawn("qte_button") && cr.y() < pr.y() + pr.h() && cr.y() + cr.h() > pr.y()
                && cr.x() > pr.x() && cr.x() < pr.x() + pr.w();
        return overlaps ? cr.x() - 4 - pr.x() : pr.w();
    }

    private double overallProgress(TreeSyncPacket.NodeEntry node) {
        if (node.scienceCost().isPresent()) {
            long totalWork = ClientResearchProgress.totalWork(node);
            return totalWork <= 0 ? 0 : Math.min(1.0, ClientResearchProgress.smoothScienceWork(node) / (double) totalWork);
        }
        return Math.max(0.0, Math.min(1.0, ClientResearchProgress.progressRatio(node)));
    }

    /**
     * §79: the bench's only two hovers, both inside what gui-standards.md §2 allows - the card gives
     * 名称のみ, and the multi-pack warning band gives the 異常のホバー原因 the 早見表 lists under
     * 「あってもよい」. The cycle counter and「◯秒 / ◯秒」are not here: they were deleted, not moved.
     */
    private void renderNodeInfoTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (helpChipHovered) {
            return; // §81: the chip's own tooltip is drawn by #render
        }
        ResourceLocation selected = ClientResearchProgress.selectedNode();
        if (selected == null) {
            return;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(selected);
        if (node == null) {
            return;
        }
        GuiLayout.Rect card = ctx.part("card", 8, NODE_ROW_Y - 8, IconGridCell.SIZE, IconGridCell.SIZE);
        if (ctx.drawn("card") && within(mouseX, mouseY, leftPos + card.x(), topPos + card.y(), card.w(), card.h())) {
            graphics.renderTooltip(font, Component.translatable(node.title()), mouseX, mouseY);
            return;
        }
        // §81: the hit box matches the band's own width now - at imageWidth - 16 it also covered
        // the QTE button, so hovering the button you were meant to click popped up the warning.
        GuiLayout.Rect pr = progressRect();
        if (!runnableHere(node) && ctx.drawn("unsupported_band")
                && within(mouseX, mouseY, leftPos + pr.x(), topPos + pr.y(), progressBarWidth(), pr.h())) {
            // §93 (実機: 1 行のまま画面幅いっぱいに伸び、狭い画面では左端が切れる): wrap like vanilla's
            // long item descriptions do.
            graphics.renderTooltip(font, font.split(Component.translatable("gui.research_lib.bench.multi_pack_unsupported"), 200),
                    mouseX, mouseY);
        }
    }

    private boolean within(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

}
