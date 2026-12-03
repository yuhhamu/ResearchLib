package com.yuhhamu.researchlib.client;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.client.edit.TreeEditController;
import com.yuhhamu.researchlib.client.edit.TreeEditHost;
import com.yuhhamu.researchlib.client.jei.ResearchLibJeiRuntime;
import com.yuhhamu.researchlib.client.ui.CompositeRecipeIcon;
import com.yuhhamu.researchlib.client.ui.IconGridCell;
import com.yuhhamu.researchlib.core.tree.ResearchTreeLayout;
import com.yuhhamu.researchlib.network.CreativeRelockNodePacket;
import com.yuhhamu.researchlib.network.CreativeUnlockNodePacket;
import com.yuhhamu.researchlib.network.DequeueNodePacket;
import com.yuhhamu.researchlib.network.EnqueueNodePacket;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.network.ReorderQueuePacket;
import com.yuhhamu.researchlib.network.ToggleRepeatPacket;
import com.yuhhamu.researchlib.network.RequestLockStatusPacket;
import com.yuhhamu.researchlib.network.RequestSyncPacket;
import com.yuhhamu.researchlib.network.SelectNodePacket;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraftforge.fml.ModList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The research tree GUI (design doc S6.4/S6.6/S6.8): Factorio-style node grid positioned by the
 * server-computed auto layout, click-to-select/queue, drag-to-pan.
 *
 * <p>2026-08-16 relayout (user request: "left card list, right tree, top-left queue" - Factorio's
 * research screen layout): the screen is split into three regions - a scrollable list of the
 * currently-synced node set on the left, the existing auto-laid-out graph canvas (S6.6) confined to
 * the right region, and a panel pinned to the top-left corner.
 *
 * <p>2026-08-16 second pass (user-provided Factorio screenshots, closer to the real "Research
 * queue" / "List of technologies" / "Technology tree" three-region layout): reworked the left
 * column - the former text-card list ({@code renderCardList}/{@code drawCard}) is now a compact
 * JEI-style icon grid ({@link #renderGridList}/{@link #drawGridCell}) with a bottom-right cost
 * badge and a hover tooltip (icons alone don't leave room for always-visible text), and the former
 * queue-only top-left panel is now a combined detail/queue panel ({@link #renderDetailPanel}) that
 * shows the hovered/selected node's icon, name, state, cost breakdown and an action button. The
 * search box now sits directly above the grid. The right-column tree canvas and its layout math
 * are unchanged.</p>
 *
 * <p>2026-08-16 third pass (two field-reported bugs + Factorio-style queue strip, from real
 * screenshots): (1) the tree canvas's hover loop used {@code mouseInCanvas && drawNode(...)} -
 * since {@code &&} short-circuits, {@code drawNode} (which does the actual drawing, not just hover
 * detection) was skipped entirely whenever the mouse wasn't over the canvas region, blanking the
 * whole tree whenever the cursor rested on the left column/grid/search box. Fixed by always calling
 * {@code drawNode} and ANDing {@code mouseInCanvas} only against its returned hover flag. (2) every
 * enabled research tree's nodes were merged into one flat, uncategorized list with no way to tell
 * them apart - a tab bar was added at the time (since removed again, see the 2026-08-17 pass
 * below).</p>
 *
 * <p>2026-08-16 fourth pass (design doc §25: Factorio-style vertical tree + hover/click
 * interactions): the server-side auto layout ({@code ResearchTreeLayout}) switched from the
 * horizontal Sugiyama-style layered layout (§6.6) to a vertical, "grows downward" pseudo-tree
 * layout (§25.2) - replaced outright rather than kept alongside a mode-switcher UI (§25.6, the
 * user's firm "ツリーは縦方向" requirement). {@link TreeSyncPacket.NodeEntry#column()} now holds the
 * generation/depth (screen Y) and {@link TreeSyncPacket.NodeEntry#row()} now holds the centered
 * horizontal position (screen X) - the opposite of before - so {@link #nodeScreenX}/
 * {@link #nodeScreenY} swap which field drives which axis (§25.2.2). Hovering a node backward-BFS-
 * highlights its full prerequisite closure (§25.3, {@link #ancestorsOf}) and dims everything else.
 * Confluence prerequisites ({@code prerequisites[1..]}, §25.2.1 point 5) are drawn as dashed lines
 * ({@link #drawConfluenceConnection}) separate from the solid primary-parent connector.</p>
 *
 * <p>2026-08-17 fifth pass (design doc §27 - GUI restructure): three changes at once. (1)
 * <b>§27.2 tree-tab removal</b>: {@code renderTreeTabs}/{@code selectedTreeId} and every "current
 * tab only" scoping ({@code currentTreeNodes()}, search, grid) are gone - every synced node across
 * every enabled tree renders together on one shared canvas now, with {@code ResearchTreeLayout}
 * itself laying each category out as its own horizontally-offset cluster (server-side,
 * §27.2/§25.2.2), so cross-category {@code prerequisites} connections that used to be skipped
 * ("outside the active tab") now draw normally - they simply cross between two clusters' positions
 * on the shared canvas. (2) <b>§25.4/§25.6 "案B" click-filter recompute</b>: clicking a "List of
 * technologies" card no longer just re-fits the camera to a subset of the cached full-tree/cluster
 * coordinates ("案A") - {@link #handleGridCardFilterClick} now calls
 * {@link ResearchTreeLayout#computeSubset} to build a fresh, compact vertical-tree layout for just
 * that subset ({@link #filterLayout}), consulted by {@link #nodeScreenX}/{@link #nodeScreenY}
 * (via {@link #rowOf}/{@link #columnOf}) whenever a filter is active; the unfiltered view still uses
 * the cached full layout as-is, never recomputed. (3) <b>§27.1 left-panel restructure</b>: the old
 * "detail panel that falls back to a text queue list, plus a queue icon strip squeezed underneath
 * the detail card" is replaced by three always-independently-visible sections stacked top to bottom
 * - {@link #renderQueueCards} (the queue as icon cards, always shown, "queue is empty" placeholder
 * when there's nothing queued), {@link #renderDetailPanel} (now placeholder-only when nothing is
 * hovered/selected - no more falling back to a queue list, since the queue has its own section
 * now), then the existing search box and grid. (4) <b>§27.3 tags</b>: {@link #computeSearchMatches}
 * now also matches against {@link TreeSyncPacket.NodeEntry#tags()}, and {@link #drawDetailCard}
 * lists them.</p>
 *
 * <p>2026-08-17 sixth pass (§29 - research start gated to double-click/button, user request: "研究の
 * 開始は、ダブルクリックorノード詳細画面での研究開始ボタンクリックにしてください"): a single left click
 * on a grid cell, queue card, or canvas node used to call {@link #onNodeClicked} directly - i.e.
 * immediately select/enqueue (start research on) whatever was clicked, which the user found too easy
 * to trigger by accident. {@link #onNodeClicked} is now only invoked from two places: (1) a
 * double-click (two left clicks on the same node within {@link #DOUBLE_CLICK_WINDOW_MS},
 * hand-rolled via {@link #isDoubleLeftClick} since {@code Screen} has no built-in double-click
 * detection) on any of the three node representations ({@link #handleQueueCardsClick},
 * {@link #handleGridClick}, the canvas node loop in {@link #mouseClicked}), or (2) the detail panel's
 * Start/Add-to-Queue button ({@link #handleDetailPanelClick}, unchanged). A single left click now
 * does nothing beyond what hovering already does - {@link #currentDetailNode} is driven by hover in
 * {@link #render}, so the detail panel already reflects whatever's under the cursor without any
 * extra "select" bookkeeping. The grid's click-to-filter behavior (§25.4/§27, above) is a view-
 * narrowing feature, not "starting research", so it deliberately still fires on every single left
 * click, unchanged. Right-click (dequeue) is likewise unaffected - it keeps firing immediately on a
 * single right-click everywhere it already did.</p>
 *
 * <p>2026-08-17 seventh pass (§30 - detail panel: click-selection instead of hover-tracking, user
 * feedback on §29: "まだホバーでノード情報表示のままです、クリックにしてください"): the §29 sixth pass
 * above assumed {@link #currentDetailNode} being hover-driven was fine to leave as-is, reasoning that
 * the cursor is already over the clicked node at click time - but in practice this meant the detail
 * panel kept flickering to whatever the mouse happened to be over as it moved, with no way to keep a
 * node "pinned" after clicking it. New field {@link #selectedNodeId} now records the id of the last
 * node left-clicked in any of the three representations ({@link #handleQueueCardsClick},
 * {@link #handleGridClick}, the canvas loop in {@link #mouseClicked}) - set on every single left click,
 * independent of the §29 double-click gate on {@link #onNodeClicked} (both can fire off the same
 * click). {@link #render} now resolves {@link #currentDetailNode} from {@link #selectedNodeId} via
 * {@link #resolveSelectedDetailNode} instead of from the frame's hover result, falling back to
 * {@code null} (placeholder) both before anything's been clicked and if the selected node drops out of
 * the current node set. {@code canvasHover}/{@code gridHover} in {@link #render} are otherwise
 * untouched - they still drive §25.3's ancestor highlight and the mouse-following tooltip
 * ({@link #renderNodeTooltip}), which stay hover-based as before.</p>
 *
 * <p>2026-09-08 (§58 - two user requests handled together). (1) <b>Creative instant unlock</b>
 * ("クリエイティブに限り、研究の即時アンロックボタンを追加してください"): a creative-only button in the
 * detail panel's otherwise-unused header strip ({@link #renderCreativeUnlockButton} /
 * {@link #creativeUnlockButtonRect()}) sends the new {@code CreativeUnlockNodePacket}, whose server
 * handler re-verifies creative mode against {@code ServerPlayer#gameMode} and then unlocks through
 * the very same {@code ResearchProgressStore#adminGrant} {@code /research grant} uses - so the §52
 * lock-index rebuild, recipe-book re-sync, {@code unlocks}/{@code reveals} effects and progress sync
 * all fire exactly as in an ordinary unlock. The client-side visibility check is UX only. (2)
 * <b>Unabridged, scrollable unlock list</b> ("+1 more の省略表示はホバー時のツールチップのみにし、詳細
 * では省略せず表示領域が足りなかった場合スクロールできるようにしてください"): {@link
 * #drawUnlocksSection} no longer caps its row count - it lays every row out inside a fixed-height,
 * {@code enableScissor}-clipped viewport ending just above the tags line / {@code detailActionY},
 * scrolled by {@link #detailUnlockScroll} (wheel handling in {@link #mouseScrolled}, reset whenever
 * the selected node changes) with a slim scrollbar while it overflows, and clips its JEI-jump
 * hitboxes to the same band so an off-screen row cannot be clicked. The "+N more" overflow line
 * survives only in the hover tooltip, whose cap is now the tooltip-only
 * {@link #TOOLTIP_MAX_UNLOCK_ROWS}.</p>
 */
public class ResearchTreeScreen extends Screen implements TreeEditHost {

    /** §82 (2026-12-03): the FTB Quests-style edit mode that replaced the separate editor screen. */
    private final TreeEditController edit = new TreeEditController(this);

    /** §81: only used by {@link #buildFilterLayout}'s defensive catch - same {@code LogUtils.getLogger()}
     * pattern the rest of this project uses. */
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int NODE_SIZE = 24;
    /** §25.2.2 axis swap: spacing between generations/depths - now the vertical (screen Y) axis. */
    private static final int GENERATION_SPACING = 64;
    /** §25.2.2 axis swap: spacing between a generation's centered X positions - now the horizontal (screen X) axis. */
    private static final int SIBLING_SPACING = 40;
    /** §25.4: min/max of the spacing-scale "zoom" used both for manual scroll-zoom and click-filter auto-fit. */
    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 1.75;
    /** §81 (レビュー「パン範囲にクランプが無く、ツリーを画面外に飛ばすと戻す手段がない」): how much of
     * the tree's bounding box {@link #clampPan()} keeps inside the canvas viewport, in screen pixels.
     * Deliberately a small overlap rather than "the whole box must stay in view" - the tree is
     * routinely far larger than the viewport, so demanding containment would make panning impossible;
     * this only guarantees there is always something on screen to grab. */
    private static final int PAN_KEEP_VISIBLE = 48;
    private static final int SEARCH_BOX_WIDTH = 150;
    private static final int SEARCH_BOX_HEIGHT = 16;
    /** §29: max gap (ms) between two left clicks on the same node for them to count as a double-click
     * (see {@link #isDoubleLeftClick}) - {@code Screen} has no built-in double-click detection. */
    private static final long DOUBLE_CLICK_WINDOW_MS = 300;

    /** Width of the left column (queue cards + detail panel + search box + grid list), screen-space pixels. */
    private static final int LEFT_PANEL_WIDTH = 180;
    private static final int LEFT_PANEL_MARGIN = 6;
    private static final int LEFT_CONTENT_WIDTH = LEFT_PANEL_WIDTH - LEFT_PANEL_MARGIN * 2;

    /** §27.2 (tree-tab removal, 2026-08-17): no more tab bar reserving vertical space - the left
     * column's first section starts at a fixed top margin again, same as before the 2026-08-16 third
     * pass introduced the (now-removed) tab bar. */
    private static final int CONTENT_TOP = 6;

    // --- §27.1 new top-of-panel section (2026-08-17): the research queue, always visible, as icon
    // cards (reusing {@link #drawGridCell}'s look) instead of the old text list/icon-strip duo that
    // used to share space with the detail panel below. ---
    private static final int QUEUE_CARDS_X = LEFT_PANEL_MARGIN;
    private static final int QUEUE_CARDS_Y = CONTENT_TOP;
    private static final int QUEUE_CARDS_HEADER_HEIGHT = 12;
    private static final int QUEUE_CARDS_ROW_Y = QUEUE_CARDS_Y + QUEUE_CARDS_HEADER_HEIGHT;
    /** Reuses the exact same 32px cell size {@link #drawGridCell} already draws at (§27.1: "既存の
     * drawGridCell相当の見た目"). */
    private static final int QUEUE_CARD_SIZE = 32;
    private static final int QUEUE_CARDS_SPACING = 3;
    private static final int QUEUE_CARDS_PANEL_HEIGHT = QUEUE_CARDS_HEADER_HEIGHT + QUEUE_CARD_SIZE + 6;
    /** §68 (F-2): edge length of the red "remove from queue" button Factorio shows when hovering a
     * queued technology's icon, and of the "?" help chip in the queue header next to it. */
    private static final int QUEUE_DELETE_BUTTON_SIZE = 9;
    private static final int QUEUE_HELP_BUTTON_SIZE = 9;
    /** §72: edge length of the repeat (🔁) chip an <b>infinite</b> node's queue card carries. Pinned
     * to the card's BOTTOM-right corner, i.e. diagonally opposite the F-5 badge strip and the §68
     * red remove button that both live in the top-right - the two hit rects are disjoint by
     * construction, which is what lets the chip be permanently visible (its own state has to be
     * readable without hovering) while the remove button stays hover-only. */
    private static final int QUEUE_REPEAT_BUTTON_SIZE = 9;
    /** §60: pixels the cursor must travel with the button held before a click on a queue card turns
     * into a reorder drag - below this, the press stays an ordinary click (select / double-click to
     * start research), so drag support costs the existing click behavior nothing. */
    private static final int QUEUE_DRAG_THRESHOLD = 3;
    /** §60: pose depth the floating "card under the cursor" and the insertion caret are drawn at, so
     * they stay above the detail panel the cursor may be dragged over. Below {@link #TOOLTIP_LAYER_Z}
     * (=400, vanilla's tooltip depth) on purpose - a tooltip should still win over a dragged card. */
    private static final int QUEUE_DRAG_LAYER_Z = 300;

    // --- Detail panel (§27.1: now placeholder-only when nothing is hovered/selected - the queue
    // list fallback is gone, replaced entirely by the queue-cards section above). ---
    private static final int DETAIL_PANEL_X = LEFT_PANEL_MARGIN;
    private static final int DETAIL_PANEL_Y = QUEUE_CARDS_Y + QUEUE_CARDS_PANEL_HEIGHT + 6;
    private static final int DETAIL_PANEL_WIDTH = LEFT_CONTENT_WIDTH;
    /** §27.3: +12px versus the pre-§27.1 118 to make room for the new tags line in {@link #drawDetailCard}.
     * §35: +50px more (130 -&gt; 180) for the new unlocks section's worst case (header + a couple of
     * rows + an overflow line), inserted directly under the cost breakdown.
     * §50 (2026-08-27): +36px more (180 -&gt; 216) since a RECIPE-kind unlock row now draws {@link
     * CompositeRecipeIcon}'s composite icon at {@link #UNLOCK_ROW_RECIPE_ICON_SIZE} instead of the
     * single small {@link #UNLOCK_ROW_ICON_SIZE} icon - each much taller than the old flat 10px
     * stride.
     * <p>§57 (2026-09-08, plan B-1): <b>deliberately left at 216</b> even though the recipe cell grew
     * 20 -&gt; 32 (row stride 22 -&gt; 34). Growing the panel instead would push the search box and
     * the grid down by the same amount, and the bottom-left technology grid is already the tightest
     * thing on this screen. The shown-row cap was cut 3 -&gt; 2 instead, which fit the taller rows
     * inside the existing budget. (§81: this whole "the panel's height is a fixed budget the grid has
     * to live with" reasoning is obsolete - the panel takes what is left over after the grid's
     * minimum, see {@link #computeLeftColumnLayout()}.)
     * <p>§58 (2026-09-08): the row cap is gone from this panel altogether - {@link
     * #drawUnlocksSection} now lays its rows out inside a fixed-height, scissor-clipped scroll
     * viewport that ends just above the tags line / {@code detailActionY}, so the row count no
     * longer feeds into this height budget at all and the panel stays at 216 for the same
     * grid-preservation reason described above.</p> */
    /** §79 (2026-10-31, gui-standards.md): 216 -> 160. The panel lost the level line, the
     * 「コスト」/「解禁されるもの」headers, the machine-count line, the tags line and the dequeue hint,
     * and its unlock list became a grid of icons - so the height those needed goes to the canvas. */
    /** §81: the former fixed {@code detailPanelHeight}, now only the CEILING - see
     * {@link #computeLeftColumnLayout()} for the height actually used. */
    private static final int DETAIL_PANEL_MAX_HEIGHT = 160;
    /** §81: the panel never shrinks below this, even on a virtual screen too short for the whole
     * left column (GUI scale 3 on a small window). Enough for the header strip plus the title/state
     * pair and the action button; the unlock grid simply gets no rows there. */
    private static final int DETAIL_PANEL_MIN_HEIGHT = 40;
    /** §81: gap between the detail panel and the search box, and between the search box and the grid. */
    private static final int SEARCH_BOX_GAP = 8;
    private static final int GRID_GAP = 8;
    /** §81: how many rows of the technology grid the layout refuses to go below. Two is the smallest
     * count that still reads as a grid (one row looks like a toolbar and gives no vertical scroll
     * affordance at all). */
    private static final int GRID_MIN_ROWS = 2;
    private static final int DETAIL_HEADER_HEIGHT = 14;
    private static final int DETAIL_CONTENT_X = DETAIL_PANEL_X + 4;
    private static final int DETAIL_CONTENT_Y = DETAIL_PANEL_Y + DETAIL_HEADER_HEIGHT + 2;
    private static final int DETAIL_ICON_SIZE = 16;
    private static final int DETAIL_ACTION_HEIGHT = 12;
    private static final int DETAIL_MAX_COST_ROWS = 3;
    /** Max rows the <b>hover tooltip</b> ({@link #renderNodeTooltip}) shows in its "what this node
     * unlocks" list before falling back to a "+N more" overflow line.
     *
     * <p>History: introduced by §35 as {@code DETAIL_MAX_UNLOCK_ROWS}, a cap shared by the detail
     * panel and the tooltip, and cut 3 -&gt; 2 by §57 purely to make the detail panel's height budget
     * work after the recipe row stride grew 22 -&gt; 34px. §58 (2026-09-08, user request "+1 more の
     * 省略表示はホバー時のツールチップのみにし、詳細では省略せず表示領域が足りなかった場合スクロール
     * できるようにしてください") removed the cap from the detail panel entirely - {@link
     * #drawUnlocksSection} now draws every row inside a scrollable, scissor-clipped viewport - so this
     * constant is <b>tooltip-only</b> and was renamed accordingly. With the detail panel no longer
     * constraining it, the value went back to §35's original 3: a mouse-following tooltip has no
     * scroll affordance of its own, so it must stay short, but the §57 reason for 2 (the panel's
     * fixed 216px height) no longer applies. */
    private static final int TOOLTIP_MAX_UNLOCK_ROWS = 3;
    /** §35: the small item icon rendered to the left of an ITEM/BLOCK/ACTION/BREWING-kind unlock
     * row's name (half the normal {@link #DETAIL_ICON_SIZE}, since a whole 16x16 icon per row would
     * blow the detail panel's height budget past what {@code detailPanelHeight} reserves). §50:
     * a RECIPE-kind row no longer uses this - see {@link #UNLOCK_ROW_RECIPE_ICON_SIZE}. */
    private static final int UNLOCK_ROW_ICON_SIZE = 8;

    /** §79: the detail panel's unlock list is a grid of bare icons - one cell per revealed thing,
     * its name on hover. 名称のみ is exactly what gui-standards.md §2 allows a tooltip to carry, and
     * it lets the list shrink from one full-width named row per unlock to eight per row. */
    private static final int UNLOCK_CELL_SIZE = 16;
    private static final int UNLOCK_CELL_SPACING = 2;
    private static final int UNLOCK_CELL_STRIDE = UNLOCK_CELL_SIZE + UNLOCK_CELL_SPACING;
    /** §50 (2026-08-27, user request: "解放されるものの一覧のレシピの行にも、レシピロックカードと同じ
     * 3層合成アイコンを使ってほしい、これは汎用的である必要があります"): the {@code cellSize} passed to
     * {@link CompositeRecipeIcon#draw} for a RECIPE-kind unlock row, in both the detail panel ({@link
     * #drawUnlockCell}) and the mouse-following tooltip ({@link #drawTooltipUnlockRow}) - larger than
     * {@link #UNLOCK_ROW_ICON_SIZE} since the composite icon needs room for its own main+corner
     * layers to stay legible, unlike a single flat item icon.
     *
     * <p>§57 (2026-09-08, plan B-1 "セル拡大による等倍描画"): 20 -&gt; 32. {@link
     * CompositeRecipeIcon#draw} sizes each corner badge at half the cell, so a 32px cell puts them at
     * exactly 16px = vanilla's native item-render size, which takes the unscaled path in {@code
     * CompositeRecipeIcon#drawScaled} and removes resampling blur from the corner badges entirely -
     * the specific reason 32 was chosen over any intermediate value. The main icon is drawn at 32
     * (a clean 2x). */
    private static final int UNLOCK_ROW_RECIPE_ICON_SIZE = 32;
    /** §50: row height (icon height + 2px breathing room) a RECIPE-kind unlock row advances by,
     * versus the flat 10px every other row (§35's original stride, also {@link #TOOLTIP_LINE_HEIGHT})
     * uses - consulted by both the detail panel's {@link #drawUnlockCell}/{@link #drawUnlocksSection}
     * and the tooltip's {@link #renderNodeTooltip} pre-draw height measurement pass, so the two never
     * disagree about how tall a RECIPE row actually is. */
    private static final int UNLOCK_ROW_RECIPE_ROW_HEIGHT = UNLOCK_ROW_RECIPE_ICON_SIZE + 2;
    /** §58: pixels the detail panel's unlock list scrolls per mouse-wheel notch. Deliberately not a
     * whole row stride - rows are of two different heights (10 vs {@link
     * #UNLOCK_ROW_RECIPE_ROW_HEIGHT}) so there is no single "one row" step that would be right for
     * a mixed list; a fixed pixel step behaves predictably either way. */
    private static final int DETAIL_UNLOCK_SCROLL_STEP = 12;
    /** §58: width of the detail panel's unlock-list scrollbar, drawn only while the list actually
     * overflows its viewport. */
    private static final int DETAIL_SCROLLBAR_WIDTH = 2;
    /** §58: height of the creative-only "instant unlock" button, sized to fit inside the otherwise
     * unused {@link #DETAIL_HEADER_HEIGHT} strip at the top of the detail panel (see
     * {@link #creativeUnlockButtonRect()} for why it lives there rather than on the action row). */
    private static final int CREATIVE_UNLOCK_BUTTON_HEIGHT = 12;

    // --- §40 (2026-08-19, user request: hover tooltip should also show "what this node unlocks",
    // with the same icon+name rows and JEI-jump click the detail panel's §35/§38 unlock section
    // already has): the mouse-following tooltip is now custom-drawn (not vanilla's
    // renderComponentTooltip, which is text-only and offers no way to add item icons or clickable
    // rows) using the same flat-fill aesthetic the rest of this screen already uses (see
    // #renderNodeTooltip). ---
    private static final int TOOLTIP_LINE_HEIGHT = 10;
    private static final int TOOLTIP_PADDING = 4;
    /** Caps how wide a single unlock row's icon+text may push the tooltip box (a long item display
     * name shouldn't blow the tooltip up arbitrarily wide) - the header lines (title/state/cost)
     * are not capped, matching the old vanilla renderComponentTooltip's own behavior of never
     * wrapping/truncating those. */
    private static final int TOOLTIP_UNLOCK_MAX_WIDTH = 150;
    /** Section 59: pose depth {@link #renderNodeTooltip} draws its whole box at, so the canvas's
     * depth-tested 3D item/block node icons can never punch through it. Matches the depth vanilla's
     * own tooltip rendering uses. The composite unlock-row icons inside the tooltip translate a
     * further +100/+300 on top of this (Section 56), which stays well inside the GUI depth range. */
    private static final int TOOLTIP_LAYER_Z = 400;

    private static final int TOOLTIP_BACKGROUND_COLOR = 0xF0100010;
    private static final int TOOLTIP_BORDER_COLOR = 0xFF555555;

    // --- Search box, directly above the technology grid (Factorio reference layout) ---
    private static final int SEARCH_BOX_X = LEFT_PANEL_MARGIN;

    // --- Bottom-left "List of technologies" compact icon grid ---
    private static final int GRID_X = LEFT_PANEL_MARGIN;
    private static final int GRID_WIDTH = LEFT_CONTENT_WIDTH;
    private static final int GRID_COLUMNS = 4;
    private static final int GRID_CELL_SIZE = 32;
    private static final int GRID_CELL_SPACING = 3;
    private static final int GRID_CELL_STRIDE = GRID_CELL_SIZE + GRID_CELL_SPACING;
    private static final int GRID_CONTENT_WIDTH = GRID_COLUMNS * GRID_CELL_SIZE + (GRID_COLUMNS - 1) * GRID_CELL_SPACING;
    private static final int GRID_START_X = GRID_X + Math.max(0, (GRID_WIDTH - GRID_CONTENT_WIDTH) / 2);

    // §31: op-only "lock status" shortcut button - fixed to the top-right corner of the screen
    // (outside the LEFT_PANEL_WIDTH=180 three-region layout entirely, §27.1), independent of pan/zoom.
    /** §79 (gui-standards.md §2「ボタンの表記 = 1 アイコンのみ」, 許容「短い動詞1語」): the labels
     * shortened, so the buttons narrow with them. */
    private static final int LOCK_STATUS_BUTTON_WIDTH = 46;
    private static final int LOCK_STATUS_BUTTON_HEIGHT = 14;
    private static final int LOCK_STATUS_BUTTON_MARGIN = 6;
    private static final int EDITOR_BUTTON_WIDTH = 46;
    private static final int EDITOR_BUTTON_HEIGHT = 14;

    // --- §81: the left column's vertical layout, derived from the virtual screen height in
    // {@link #computeLeftColumnLayout()} instead of being a chain of compile-time constants. ---
    /** §81: the detail panel's height this frame, {@link #DETAIL_PANEL_MIN_HEIGHT}..{@link #DETAIL_PANEL_MAX_HEIGHT}. */
    private int detailPanelHeight = DETAIL_PANEL_MAX_HEIGHT;
    /** §81: the detail panel's action-button row, {@code panel bottom - button - 4}. */
    private int detailActionY = DETAIL_PANEL_Y + DETAIL_PANEL_MAX_HEIGHT - DETAIL_ACTION_HEIGHT - 4;
    /** §81: top of the search box. */
    private int searchBoxY = DETAIL_PANEL_Y + DETAIL_PANEL_MAX_HEIGHT + SEARCH_BOX_GAP;
    /** §81: top of the technology grid. */
    private int gridY = DETAIL_PANEL_Y + DETAIL_PANEL_MAX_HEIGHT + SEARCH_BOX_GAP + SEARCH_BOX_HEIGHT + GRID_GAP;

    private double panX = LEFT_PANEL_WIDTH + 40;
    private double panY = 40;
    private double dragStartX;
    private double dragStartY;
    private boolean dragging;

    /** §25.4: manual scroll-zoom / click-filter auto-fit scale factor, applied to node spacing (see {@link #nodeSize()}). */
    private double zoom = 1.0;

    /** §25.4: the node currently driving the click-to-filter view, or {@code null} when unfiltered. */
    private ResourceLocation filterNodeId;

    /** §27/§25.6 "案B": the freshly-recomputed compact layout for {@link #filterNodeId}'s subset, or
     * {@code null} when unfiltered - consulted by {@link #rowOf}/{@link #columnOf} in place of the
     * synced {@link TreeSyncPacket.NodeEntry#row()}/{@link TreeSyncPacket.NodeEntry#column()}
     * whenever non-null. Recomputed once per filter click ({@link #handleGridCardFilterClick}), never
     * per-frame - the unfiltered/full-tree view never touches this and always uses the cached
     * synced coordinates directly. */
    private Map<ResourceLocation, ResearchTreeLayout.Position> filterLayout;

    /** §81: the {@link ClientResearchTreeData#generation()} {@link #filterLayout} was computed from.
     * A mismatch means a {@code TreeSyncPacket} has landed since, so the layout no longer covers the
     * subset and is rebuilt in {@link #render} - see the comment there. */
    private int filterLayoutGeneration = -1;

    // --- §81: per-sync display caches. Everything in here used to be rebuilt per node PER FRAME. ---
    /** §81: tree-sync generation {@link #unlockRowCache}/{@link #unlockSearchTextCache}/
     * {@link #iconStackCache}/{@link #packIconCache} were filled from. */
    private int cachedTreeGeneration = -1;
    /** §81: progress-sync generation {@link #badgeCellCache} was filled from. */
    private int cachedProgressGeneration = -1;
    /**
     * §81 (レビュー「検索中、毎フレーム全ノードの reveals をレシピ解決している」): nodeId -&gt; its
     * resolved {@link UnlockRow}s. {@link #resolveUnlockRows} runs a {@code RecipeManager#byKey} plus
     * {@link CompositeRecipeIcon#resolveIcons} plus a {@code getHoverName().getString()} per reveal,
     * and it was called from the per-frame search pass ({@link #unlockMatch}), the tooltip and the
     * detail panel. With ~130 nodes x ~20 reveals the search pass alone was ~2600 recipe resolutions
     * every frame as soon as the box held one character. Same reasoning as §73's {@link #searchRank}.
     */
    private final Map<ResourceLocation, List<UnlockRow>> unlockRowCache = new HashMap<>();
    /** §81: nodeId -&gt; every searchable string of that node's unlock rows, pre-lower-cased and
     * joined, so {@link #unlockMatch} is one {@code contains} instead of a resolution pass. */
    private final Map<ResourceLocation, String> unlockSearchTextCache = new HashMap<>();
    /** §81 (レビュー「毎フレームのアロケーション」): nodeId -&gt; its card icon stack. {@code
     * new ItemStack(...)} per node per card surface per frame was ~130 allocations a frame on its own. */
    private final Map<ResourceLocation, ItemStack> iconStackCache = new HashMap<>();
    /** §81: nodeId -&gt; the §74 bottom-left pack strip's stacks (a fresh {@code ArrayList} plus one
     * {@code ItemStack} per required pack, per node, per frame before §81). */
    private final Map<ResourceLocation, List<ItemStack>> packIconCache = new HashMap<>();
    /**
     * §81: nodeId -&gt; the §68 (F-5) corner-badge cells. Keyed by node alone even though
     * {@link #badgeCells(TreeSyncPacket.NodeEntry, int)} takes a level, because since §74 the only
     * badge ever DRAWN is the infinity marker ({@link #badgesOf} keeps just that one), whose glyph and
     * colours are structural - the level only reaches the tooltip's {@link #nodeLegends} text, which
     * is not cached. The cache is still dropped on every progress sync as well, so that if a future
     * badge does become level-dependent this cannot quietly go stale.
     */
    private final Map<ResourceLocation, List<IconGridCell.CornerBadge>> badgeCellCache = new HashMap<>();

    /** The canvas node set as of the last {@link #render} call (post-filter), reused by click handlers. */
    private List<TreeSyncPacket.NodeEntry> currentCanvasNodes = List.of();

    /** Grid scroll offset in pixels, clamped in {@link #renderGridList}. */
    private double gridScroll = 0;

    /** Non-null when opened via the JEI "lock" button (design doc S12.2) to pan/highlight a node. */
    private final ResourceLocation focusNodeId;

    /** §81: set once {@link #init()} has centred the camera on {@link #focusNodeId}. {@code init} is
     * re-run on every window resize, so without this flag every resize re-centred the view and
     * discarded the player's own pan/zoom. */
    private boolean focusApplied;

    /** S15.4: the search box; non-null once {@link #init()} has run. */
    private EditBox searchBox;

    /**
     * The node currently shown in the top-left detail panel: resolved every {@link #render} from
     * {@link #selectedNodeId} (§30 - click-driven, not hover-driven), or {@code null} (placeholder
     * shown instead, §27.1) when nothing has been clicked yet or the previously-clicked node no
     * longer exists in the current node set. Recomputed once per {@link #render} and reused by
     * {@link #handleDetailPanelClick} so the two stay in sync.
     */
    private TreeSyncPacket.NodeEntry currentDetailNode;

    /** §30: the id of the node last left-clicked (in the grid, a queue card, or the canvas), or
     * {@code null} if none has been clicked yet this screen session - drives {@link #currentDetailNode}
     * and stays put as the mouse moves (unlike the pre-§30 hover-driven behavior). Cleared implicitly
     * whenever it no longer resolves to a node in the current node set (see {@link #render}). */
    private ResourceLocation selectedNodeId;

    /** §29: the node id of the most recent left click not yet resolved as part of a double-click, or
     * {@code null}; paired with {@link #lastLeftClickTimeMs}. See {@link #isDoubleLeftClick}. */
    /** §58: scroll offset (px, 0 = top) of the detail panel's now-unabridged "解放されるもの" list.
     * Clamped to {@code [0, detailUnlockMaxScroll]} by {@link #drawUnlocksSection} every frame, so a
     * datapack re-sync that shortens the list can never leave it scrolled past the end. */
    private double detailUnlockScroll;
    /** §58: max useful value of {@link #detailUnlockScroll} (content height - viewport height) for
     * the node drawn in the last frame, or 0 when the list fits (or nothing is selected). Recomputed
     * from scratch each frame; {@link #mouseScrolled} only claims the wheel while this is positive. */
    private double detailUnlockMaxScroll;
    /** §58: the node {@link #detailUnlockScroll} currently belongs to - when the detail panel switches
     * to a different node (or to none), the offset is reset to the top rather than carried over. */
    private ResourceLocation detailUnlockScrollNodeId;
    /** §81: the hovered unlock cell's name tooltip, held back by {@link #drawUnlocksSection} until
     * the end of {@link #renderDetailPanel} so nothing drawn later in the panel covers it. */
    private Component pendingUnlockTooltip;
    private int pendingUnlockTooltipX;
    private int pendingUnlockTooltipY;

    private ResourceLocation lastLeftClickNodeId;
    private long lastLeftClickTimeMs;

    /** §60 (2026-09-08, ユーザー要望「ドラッグで移動できるようにしてください」): the queue card the left
     * button went down on, or {@code null}. Set on press, cleared on release - {@link #queueDragActive}
     * only flips true once the cursor has actually moved {@link #QUEUE_DRAG_THRESHOLD} pixels, which is
     * what keeps a plain click from being read as a zero-distance drag. */
    private ResourceLocation queueDragNodeId;
    /** §72: the queue <b>index</b> the drag started from. The node id alone stopped identifying a
     * card once the queue became a multiset (the same levelled research can occupy several cards),
     * so both the drag and the red remove button address entries by index now. -1 = nothing armed. */
    private int queueDragIndex = -1;
    private boolean queueDragActive;
    private double queueDragStartX;
    private double queueDragStartY;
    /** §68 (F-2): set every frame by {@link #renderQueueCards} when the cursor is over the queue
     * header's "?" chip, consumed at the very end of {@link #render} (the help tooltip has to be
     * drawn after the node tooltip, never both - the chip is in the header, not over a card). */
    private boolean queueHelpHovered;
    /** §72: the level the hovered queue card stands for, or 0 when the hover did not come from the
     * queue strip. Lets {@link #renderNodeTooltip} describe <em>that entry</em> ("レベル 3 / 5" and
     * that level's scaled cost) rather than the level currently in progress, which is what the same
     * node's canvas/grid cards correctly show. */
    private int hoveredQueueLevel;
    /**
     * §73 (2026-09-11, 実機検証 FAIL「キュー上のすべての表示がリンクしている」): the queue INDEX of the
     * hovered card, or {@code -1} when the hover did not come from the queue strip. §72 made the
     * queue a multiset but left the tooltip's state line and its ETA block keyed on the node id, so
     * hovering the 2nd/3rd card of the node being researched claimed that entry was 研究中 and
     * attached the live completion estimate to it. Both now key on this instead: only index 0 is the
     * entry actually being worked on.
     */
    private int hoveredQueueIndex = -1;
    /**
     * §73: the inline notice currently shown at the bottom of the tree screen (a queue/level refusal
     * pushed by {@code ResearchNoticePacket}), or {@code null}. Wall-clock deadline rather than a
     * tick counter because this screen has no tick hook of its own.
     */
    private Component noticeText;
    private long noticeExpiryMs;
    /** §60: index of the queue entry drawn in the strip's leftmost cell (mouse-wheel scrolled) - the
     * strip only fits {@link #queueCardCapacity()} cards, and auto-queued prerequisite chains can
     * easily be longer than that. Clamped in {@link #queueCardSlots()} every time it is used, so a
     * shorter queue arriving from a resync can never leave it scrolled past the end. */
    private int queueScroll;

    /** §73: how long an inline notice stays on screen, and how much of that is the fade-out. */
    private static final long NOTICE_DURATION_MS = 4000L;
    private static final long NOTICE_FADE_MS = 800L;
    /** §73: gap between the notice plate and the bottom edge of the screen. */
    private static final int NOTICE_BOTTOM_MARGIN = 24;

    /**
     * §73 (2026-09-11, 実機検証 FAIL「検索でヒットしたノードが一覧の上位に来ない」): node id -&gt; search
     * relevance rank for the query currently in the box (lower = better), recomputed once per frame
     * by {@link #computeSearchMatches} and consumed by {@link #gridOrder}. Empty while the box is
     * empty, which is what keeps the default ordering untouched when nothing is being searched.
     *
     * <p>Cached rather than recomputed inside {@code gridOrder} because the ranks fall out of the
     * match pass for free, and re-deriving them per comparison would re-run {@link #unlockMatch}
     * (recipe-manager lookups, item/potion display names) O(n log n) times per frame.</p>
     */
    private Map<ResourceLocation, Integer> searchRank = Map.of();

    public ResearchTreeScreen() {
        this(null);
    }

    /**
     * Opens focused on {@code focusNodeId} (e.g. from the JEI locked-recipe badge, §12.2/§63).
     *
     * <p>§63: this also <b>selects</b> the node, i.e. the detail panel opens already showing it -
     * previously the focus only panned the canvas and drew a gold border, leaving the panel on its
     * "no node selected" placeholder, so arriving from JEI told the player where to look but nothing
     * about what to research. Selection is set here rather than in {@link #init()} on purpose:
     * {@code init} re-runs on every window resize, and re-selecting the JEI node then would fight
     * with whatever the player has clicked since. The pan/scroll half stays in {@code init}, which is
     * the first point {@code width}/{@code height} are known.</p>
     */
    public ResearchTreeScreen(ResourceLocation focusNodeId) {
        super(Component.translatable("gui.research_lib.research_tree"));
        this.focusNodeId = focusNodeId;
        this.selectedNodeId = focusNodeId;
    }

    @Override
    protected void init() {
        super.init();
        // §81: before anything that positions a widget - the search box below reads searchBoxY.
        computeLeftColumnLayout();
        NetworkHandler.CHANNEL.sendToServer(new RequestSyncPacket());
        // §81 (実機レビュー「JEIから開いた画面でリサイズするとパン・ズームが消える」): init() re-runs on
        // every window resize, so this unconditionally threw away whatever the player had panned and
        // zoomed to. It is a ONE-SHOT "open the screen looking at this node" action, so it is gated
        // on focusApplied now. The coordinates also go through rowOf/columnOf rather than the synced
        // node.row()/node.column(): with a click-filter active the node is actually drawn at
        // filterLayout's recomputed position, and centring on the synced one put it off-screen.
        if (focusNodeId != null && !focusApplied) {
            TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(focusNodeId);
            if (node != null) {
                focusApplied = true;
                zoom = 1.0;
                double canvasCenterX = LEFT_PANEL_WIDTH + (width - LEFT_PANEL_WIDTH) / 2.0;
                // §25.2.2 axis swap: row (centered X position) drives screen X, column (depth) drives screen Y.
                panX = canvasCenterX - NODE_SIZE / 2.0 - rowOf(node) * SIBLING_SPACING;
                panY = height / 2.0 - NODE_SIZE / 2.0 - columnOf(node) * GENERATION_SPACING;
            }
        }

        // S15.4: search/filter box, directly above the technology grid (Factorio reference layout).
        String previousQuery = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, SEARCH_BOX_X, searchBoxY, SEARCH_BOX_WIDTH, SEARCH_BOX_HEIGHT,
                Component.translatable("gui.research_lib.search_placeholder"));
        searchBox.setHint(Component.translatable("gui.research_lib.search_placeholder"));
        searchBox.setMaxLength(64);
        searchBox.setValue(previousQuery);
        addRenderableWidget(searchBox);
    }

    /**
     * §81 (実機確認 FAIL「GUI高さ240で技術一覧グリッドと検索欄が画面外に出る」): works the left column's
     * vertical layout out from the virtual screen height, instead of chaining compile-time constants
     * off a fixed detail-panel height.
     *
     * <p>The bug: with {@code detailPanelHeight} pinned at 160, {@code searchBoxY} was always
     * {@code 62 + 160 + 8 = 230} and {@code gridY} always 254. A 854x480 window at GUI scale 2 is a
     * 427x240 virtual screen, so the 16px search box ran from 230 to 246 (bottom 6px clipped) and the
     * grid started 14px <em>below</em> the screen. Worse, {@code handleGridClick}'s
     * {@code mouseY >= 254 && mouseY < height - 6} can never both hold when {@code height} is 240,
     * so the grid was not merely invisible but unclickable. (実機 {@code gui widgets}:
     * {@code guiHeight:240} against an EditBox at {@code y:230,h:16}.)</p>
     *
     * <p>The fix works downward from a floor: whatever the search box, the gaps, {@link #GRID_MIN_ROWS}
     * grid rows and the bottom margin need is reserved first, and the detail panel takes the rest up
     * to {@link #DETAIL_PANEL_MAX_HEIGHT}. That also addresses the review's「詳細パネルの下2/3が常に
     * 空白」 on short screens - the panel is now exactly as tall as there is room for.</p>
     *
     * <p>Worked example at {@code height = 240}: the reserved floor is
     * {@code 8 + 16 + 8 + 67 + 6 = 105}, so {@code detailPanelHeight = min(160, 240 - 62 - 105) = 73},
     * {@code searchBoxY = 62 + 73 + 8 = 143} (box ends at 159, fully on screen),
     * {@code gridY = 143 + 16 + 8 = 167}, and the grid's viewport runs 167..234 = 67px, which is
     * exactly two 32px rows plus their 3px gap. At {@code height = 480} the floor leaves 313px, so the
     * panel clamps to 160 and every number is byte-for-byte what it was before §81.</p>
     */
    private void computeLeftColumnLayout() {
        // GRID_MIN_ROWS cells plus the gaps BETWEEN them (no trailing gap - the last row ends at its
        // own bottom edge), which is what renderGridList's own row arithmetic assumes.
        // §93 (実機: GUI 427x240 で詳細パネルの解禁アイコンが上半分しか見えなかった): on a short screen
        // the grid only has to guarantee one visible row - it scrolls - so the detail panel gets the
        // other row's height instead.
        int gridMinRows = height < 300 ? 1 : GRID_MIN_ROWS;
        int gridMinHeight = gridMinRows * GRID_CELL_STRIDE - GRID_CELL_SPACING;
        int reservedBelowPanel = SEARCH_BOX_GAP + SEARCH_BOX_HEIGHT + GRID_GAP + gridMinHeight + LEFT_PANEL_MARGIN;
        detailPanelHeight = Math.max(DETAIL_PANEL_MIN_HEIGHT,
                Math.min(DETAIL_PANEL_MAX_HEIGHT, height - DETAIL_PANEL_Y - reservedBelowPanel));
        detailActionY = detailPanelBottom() - DETAIL_ACTION_HEIGHT - 4;
        // On a screen so short that even DETAIL_PANEL_MIN_HEIGHT overruns the floor, the search box
        // still wins: it is the only control here with no alternative (the grid scrolls, the panel's
        // content is also in the hover tooltip), so it is clamped onto the screen unconditionally.
        searchBoxY = Math.min(detailPanelBottom() + SEARCH_BOX_GAP,
                Math.max(DETAIL_PANEL_Y, height - LEFT_PANEL_MARGIN - SEARCH_BOX_HEIGHT));
        gridY = searchBoxY + SEARCH_BOX_HEIGHT + GRID_GAP;
    }

    /** §81: bottom edge of the detail panel - the one place the panel's extent is spelled out, so the
     * fill, the click bounds, the wheel bounds and the tooltip's avoidance rule cannot drift apart. */
    private int detailPanelBottom() {
        return DETAIL_PANEL_Y + detailPanelHeight;
    }

    /**
     * §81: drops whichever display caches the latest syncs have invalidated. Called once at the top
     * of {@link #render}; the two generations are tracked separately on purpose, because a
     * {@code SyncProgressPacket} arrives several times a second and must not throw away the
     * expensive recipe resolutions, which only the tree itself can change.
     */
    private void refreshDerivedCaches() {
        int treeGeneration = ClientResearchTreeData.generation();
        if (treeGeneration != cachedTreeGeneration) {
            cachedTreeGeneration = treeGeneration;
            unlockRowCache.clear();
            unlockSearchTextCache.clear();
            iconStackCache.clear();
            packIconCache.clear();
            badgeCellCache.clear();
        }
        int progressGeneration = ClientResearchProgress.generation();
        if (progressGeneration != cachedProgressGeneration) {
            cachedProgressGeneration = progressGeneration;
            badgeCellCache.clear();
        }
    }

    /** §81: {@link #resolveUnlockRows}, memoised per tree sync - see {@link #unlockRowCache}. */
    private List<UnlockRow> unlockRowsOf(TreeSyncPacket.NodeEntry node) {
        List<UnlockRow> cached = unlockRowCache.get(node.id());
        if (cached == null) {
            cached = resolveUnlockRows(node);
            unlockRowCache.put(node.id(), cached);
        }
        return cached;
    }

    /** §81: the lower-cased haystack {@link #unlockMatch} searches - see {@link #unlockSearchTextCache}. */
    private String unlockSearchText(TreeSyncPacket.NodeEntry node) {
        String cached = unlockSearchTextCache.get(node.id());
        if (cached == null) {
            StringBuilder builder = new StringBuilder();
            for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
                builder.append(reveal.id().toString().toLowerCase(Locale.ROOT)).append('\n');
            }
            for (UnlockRow row : unlockRowsOf(node)) {
                builder.append(row.name().toLowerCase(Locale.ROOT)).append('\n');
            }
            cached = builder.toString();
            unlockSearchTextCache.put(node.id(), cached);
        }
        return cached;
    }

    /** §81: {@code node}'s card icon stack, allocated once per tree sync - see {@link #iconStackCache}. */
    private ItemStack iconStackOf(TreeSyncPacket.NodeEntry node) {
        ItemStack cached = iconStackCache.get(node.id());
        if (cached == null) {
            cached = new ItemStack(BuiltInRegistries.ITEM.get(node.icon()));
            iconStackCache.put(node.id(), cached);
        }
        return cached;
    }

    /** §81: {@link #packIconsOf}, allocated once per tree sync - see {@link #packIconCache}. */
    private List<ItemStack> packIcons(TreeSyncPacket.NodeEntry node) {
        List<ItemStack> cached = packIconCache.get(node.id());
        if (cached == null) {
            cached = packIconsOf(node);
            packIconCache.put(node.id(), cached);
        }
        return cached;
    }

    /** §81: {@link #badgeCells(TreeSyncPacket.NodeEntry, int)}, memoised - see {@link #badgeCellCache}. */
    private List<IconGridCell.CornerBadge> badgeCellsCached(TreeSyncPacket.NodeEntry node, int level) {
        List<IconGridCell.CornerBadge> cached = badgeCellCache.get(node.id());
        if (cached == null) {
            cached = badgeCells(node, level);
            badgeCellCache.put(node.id(), cached);
        }
        return cached;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        // §81 (実機レビュー「キャンバスの背景がワールドのままで暗転が弱く、ノードが芝生に埋もれる。
        // ホットバーまで透けている」/「左パネルは真っ黒なのに右だけ明るく統一感がない」): one veil over
        // the whole screen, drawn before anything else. Screen#renderBackground's vanilla gradient is
        // tuned for an inventory-sized window with its own opaque texture on top; this screen has no
        // texture at all on the right-hand two thirds, so grass and the hotbar showed through behind
        // the nodes. Applied screen-wide rather than only to the canvas so the left column's own
        // panels sit on the same base tone - that uniformity was the other half of the report.
        graphics.fill(0, 0, width, height, 0xC0000000);

        // §81: everything cached off a sync (icon stacks, pack strips, resolved unlock rows) is
        // checked for staleness exactly once per frame, before any of it is read.
        refreshDerivedCaches();

        List<TreeSyncPacket.NodeEntry> treeNodes = currentTreeNodes();

        // §25.4/§27 stale filter reference (e.g. a datapack reload removed the node) - fall back to unfiltered.
        if (filterNodeId != null && ClientResearchTreeData.node(filterNodeId) == null) {
            filterNodeId = null;
            filterLayout = null;
        }
        // §81: ... and a filter whose layout predates the current tree sync. filterLayout used to be
        // computed once per filter click and then trusted forever, so a TreeSyncPacket that added a
        // node to the subset left that node with no entry in it - rowOf/columnOf then silently fell
        // back to its SYNCED full-tree coordinates and drew it on its own, far away from the compact
        // subset. Recomputed rather than dropped, so an open filter survives a re-sync intact; the
        // camera is deliberately NOT re-fitted, since the player may have panned since clicking.
        if (filterNodeId != null && filterLayout != null && filterLayoutGeneration != cachedTreeGeneration) {
            TreeSyncPacket.NodeEntry refreshed = ClientResearchTreeData.node(filterNodeId);
            Map<ResourceLocation, ResearchTreeLayout.Position> relaid =
                    refreshed == null ? null : buildFilterLayout(refreshed);
            if (relaid == null) {
                filterNodeId = null;
                filterLayout = null;
            } else {
                filterLayout = relaid;
                filterLayoutGeneration = cachedTreeGeneration;
            }
        }
        TreeSyncPacket.NodeEntry filterNode = filterNodeId != null ? ClientResearchTreeData.node(filterNodeId) : null;
        List<TreeSyncPacket.NodeEntry> canvasNodes = (filterNode != null && filterLayout != null)
                ? filteredCanvasNodes(filterNode, treeNodes) : treeNodes;
        currentCanvasNodes = canvasNodes;
        // §81: the pan clamp needs the node set it is clamping against, so it runs once the canvas
        // node set for this frame is known and before anything is positioned from panX/panY.
        clampPan();

        graphics.fill(LEFT_PANEL_WIDTH, 0, LEFT_PANEL_WIDTH + 1, height, 0x66FFFFFF);

        Set<ResourceLocation> matched = computeSearchMatches(treeNodes);

        TreeSyncPacket.NodeEntry canvasHover = renderTreeCanvas(graphics, mouseX, mouseY, matched, canvasNodes);
        TreeSyncPacket.NodeEntry gridHover = renderGridList(graphics, mouseX, mouseY, matched, treeNodes);
        TreeSyncPacket.NodeEntry directHover = canvasHover != null ? canvasHover : gridHover;
        // §30: the detail panel now tracks the last-clicked node (selectedNodeId), not whatever's
        // under the cursor - canvasHover/gridHover above are still computed (and still drive the
        // ancestor highlight inside renderTreeCanvas), just no longer feed currentDetailNode.
        currentDetailNode = resolveSelectedDetailNode(treeNodes);

        // §40: once the cursor leaves the hovered node/grid cell, keep the mouse-following tooltip
        // alive (see {@link #stickyTooltipNodeId}'s javadoc) as long as the cursor is still
        // somewhere inside the tooltip's own last-drawn rect. Deliberately does NOT feed back into
        // `directHover`/canvasHover/gridHover themselves - only the tooltip's own hover result below
        // is affected, so §25.3's ancestor highlight is untouched.
        TreeSyncPacket.NodeEntry hovered = directHover;
        boolean stickyContinuation = false;
        if (hovered == null && tooltipRect != null && stickyTooltipNodeId != null
                && mouseX >= tooltipRect[0] && mouseX < tooltipRect[2]
                && mouseY >= tooltipRect[1] && mouseY < tooltipRect[3]) {
            TreeSyncPacket.NodeEntry sticky = ClientResearchTreeData.node(stickyTooltipNodeId);
            if (sticky != null) {
                hovered = sticky;
                stickyContinuation = true;
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);

        // §60: queue cards now report their own hover so a queued node gets the same tooltip a
        // canvas/grid node does - that tooltip is where a greyed-out card explains itself
        // ("前提が未達です"). A direct canvas/grid hover still wins; a queue hover is never a §40
        // sticky continuation, so the frozen-position path is explicitly turned off for it.
        TreeSyncPacket.NodeEntry queueHover = renderQueueCards(graphics, mouseX, mouseY);
        if (hovered == null && queueHover != null) {
            hovered = queueHover;
            stickyContinuation = false;
        } else {
            hoveredQueueLevel = 0; // §72: a canvas/grid hover describes the level in progress
            hoveredQueueIndex = -1; // §73: ... and is never "the queue entry being researched"
        }
        renderDetailPanel(graphics, mouseX, mouseY);
        renderLockStatusButton(graphics, mouseX, mouseY);
        renderEditorButton(graphics, mouseX, mouseY);

        if (edit.blocksHover()) {
            hovered = null;
        }
        if (queueHelpHovered) {
            // §68 (F-2): drawn after everything else (vanilla's own tooltip renderer already
            // translates to z=400, matching §59's TOOLTIP_LAYER_Z). Mutually exclusive with the node
            // tooltip in practice - the chip lives in the queue header, not over a card.
            graphics.renderComponentTooltip(font, queueHelpLines(), mouseX, mouseY);
        } else if (hovered != null) {
            renderNodeTooltip(graphics, hovered, mouseX, mouseY, stickyContinuation);
        } else {
            // §40: nothing hovered and the cursor isn't inside the frozen tooltip rect either -
            // clear the sticky state so a stale rect/hitbox list can never survive into a later
            // frame (matches the unconditional-clear pattern {@link #renderDetailPanel} already
            // uses for {@link #unlockRowHitboxes}).
            stickyTooltipNodeId = null;
            tooltipRect = null;
            tooltipUnlockHitboxes.clear();
        }

        // §73: drawn last so it sits above the canvas, the panels and the tooltip alike.
        renderNotice(graphics);
        // §82: edit-mode overlay (banner, drag target, connect line, context menu) above all of it.
        edit.render(graphics, mouseX, mouseY);
    }

    /**
     * §73 (2026-09-11, 実機検証 FAIL「研究GUIからアクションバーは非常に見づらい」): shows a refusal
     * reason (level cap, queue full, ...) pushed by {@code ResearchNoticePacket} while this screen is
     * open. The server used to put these straight on the vanilla action bar, which on this screen is
     * hidden behind the bottom of the technology grid and nowhere near where the player is looking.
     *
     * <p>Called by the packet handler, not by this class - see {@code ResearchNoticePacket#handle},
     * which falls back to the action bar when the tree screen is not the active screen.</p>
     */
    public void showNotice(Component text) {
        this.noticeText = text;
        this.noticeExpiryMs = System.currentTimeMillis() + NOTICE_DURATION_MS;
    }

    /**
     * §73: the notice itself - one line, centred over the tree canvas near the bottom of the screen,
     * on its own dark plate, fading out over the last {@link #NOTICE_FADE_MS}. Positioned over the
     * canvas (x &gt;= {@link #LEFT_PANEL_WIDTH}) rather than the screen's true centre so it can never
     * cover the queue strip or the detail panel the player is reading.
     */
    private void renderNotice(GuiGraphics graphics) {
        if (noticeText == null) {
            return;
        }
        long remaining = noticeExpiryMs - System.currentTimeMillis();
        if (remaining <= 0) {
            noticeText = null;
            return;
        }
        float alpha = remaining >= NOTICE_FADE_MS ? 1.0F : remaining / (float) NOTICE_FADE_MS;
        int alphaBits = Math.max(8, Math.round(alpha * 255));
        // §82: the edit mode's server messages can be long; cut one that would run off the window.
        Component noticeText = this.noticeText;
        int roomWidth = width - 16;
        if (font.width(noticeText) > roomWidth) {
            noticeText = Component.literal(font.plainSubstrByWidth(noticeText.getString(), roomWidth - font.width("...")) + "...");
        }
        int textWidth = font.width(noticeText);
        int centerX = LEFT_PANEL_WIDTH + (width - LEFT_PANEL_WIDTH) / 2;
        // Centred over the canvas, but never so far right that the plate leaves the screen.
        centerX = Math.min(centerX, width - 6 - textWidth / 2 - 4);
        centerX = Math.max(centerX, 6 + textWidth / 2 + 4);
        int boxX0 = centerX - textWidth / 2 - 6;
        int boxX1 = centerX + textWidth / 2 + 6;
        int boxY0 = height - NOTICE_BOTTOM_MARGIN - 12;
        int boxY1 = boxY0 + 14;

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, TOOLTIP_LAYER_Z);
        graphics.fill(boxX0, boxY0, boxX1, boxY1, (Math.round(alpha * 0xC0) << 24));
        graphics.fill(boxX0, boxY0, boxX1, boxY0 + 1, (alphaBits << 24) | 0x00FFD24A);
        graphics.fill(boxX0, boxY1 - 1, boxX1, boxY1, (alphaBits << 24) | 0x00FFD24A);
        graphics.drawString(font, noticeText, centerX - textWidth / 2, boxY0 + 3, (alphaBits << 24) | 0x00FFFFFF, true);
        graphics.pose().popPose();
    }

    /**
     * §30: resolves {@link #currentDetailNode} from {@link #selectedNodeId} against {@code treeNodes}
     * (the current frame's {@link #currentTreeNodes()} result, i.e. every synced node across every
     * enabled tree, §27.2) rather than from hover. Returns {@code null} - and the detail panel falls
     * back to its "no node selected" placeholder - both when nothing has been clicked yet
     * ({@code selectedNodeId == null}) and when the previously-clicked node no longer exists in
     * {@code treeNodes} (e.g. a datapack reload / tree re-sync removed it), matching how
     * {@link #filterNodeId} already guards against the same kind of stale reference above.
     */
    private TreeSyncPacket.NodeEntry resolveSelectedDetailNode(List<TreeSyncPacket.NodeEntry> treeNodes) {
        if (selectedNodeId == null) {
            return null;
        }
        for (TreeSyncPacket.NodeEntry node : treeNodes) {
            if (node.id().equals(selectedNodeId)) {
                return node;
            }
        }
        return null;
    }

    /**
     * §27.2 (tree-tab removal, 2026-08-17): every synced node, across every currently-enabled tree
     * (S13.9's live enable/disable resolution already filters this out server-side, {@code
     * NetworkHandler#buildTreeSyncPacket}) - the per-tab {@link ResourceLocation} scoping this used
     * to apply (the now-removed {@code selectedTreeId}) is gone, so every render/click/search
     * codepath that goes through here always sees the full multi-cluster node set (§27.2's
     * "常に全ツリーを対象にする" requirement).
     */
    private List<TreeSyncPacket.NodeEntry> currentTreeNodes() {
        return ClientResearchTreeData.nodes();
    }

    /**
     * S15.4: substring match (case-insensitive) against the node's localized title/description, or
     * (§27.3, added 2026-08-17) any of its {@code tags} - scoped to {@code nodes} (§27.2: always
     * every synced node now, no more per-tab restriction). Returns {@code null} when the search box
     * is empty (meaning "no filter active" - every node renders normally), otherwise the set of
     * matching node IDs (possibly empty). Drives both the canvas ({@link #renderTreeCanvas}) and the
     * grid list ({@link #renderGridList}).
     */
    private Set<ResourceLocation> computeSearchMatches(List<TreeSyncPacket.NodeEntry> nodes) {
        String query = searchBox == null ? "" : searchBox.getValue().trim();
        if (query.isEmpty()) {
            searchRank = Map.of(); // §73: no query -> grid keeps its ordinary category/column order
            return null;
        }
        String needle = query.toLowerCase(Locale.ROOT);
        Set<ResourceLocation> matched = new HashSet<>();
        Map<ResourceLocation, Integer> ranks = new HashMap<>();
        for (TreeSyncPacket.NodeEntry node : nodes) {
            String title = Component.translatable(node.title()).getString().toLowerCase(Locale.ROOT);
            String description = Component.translatable(node.description()).getString().toLowerCase(Locale.ROOT);
            boolean tagMatch = false;
            for (String tag : node.tags()) {
                if (tag.toLowerCase(Locale.ROOT).contains(needle)) {
                    tagMatch = true;
                    break;
                }
            }
            // §35 (2026-08-17, user request "検索の対象に解禁されるものを含めるようにしてください"):
            // only bothers resolving unlockMatch (recipe-manager lookups, item/potion display names,
            // ...) when title/description/tags didn't already decide the match, since it's the most
            // expensive of the four checks.
            // §73: the same pass now also records WHY it matched, as a relevance rank - a name the
            // query starts beats a name that merely contains it, which beats a tag, which beats a
            // description/unlock-list hit. That is the order gridOrder puts the cards in.
            if (title.startsWith(needle)) {
                matched.add(node.id());
                ranks.put(node.id(), RANK_TITLE_PREFIX);
            } else if (title.contains(needle)) {
                matched.add(node.id());
                ranks.put(node.id(), RANK_TITLE_CONTAINS);
            } else if (tagMatch) {
                matched.add(node.id());
                ranks.put(node.id(), RANK_TAG);
            } else if (description.contains(needle) || unlockMatch(node, needle)) {
                matched.add(node.id());
                ranks.put(node.id(), RANK_OTHER);
            }
        }
        searchRank = ranks;
        return matched;
    }

    /**
     * §35: whether any of {@code node}'s revealed unlock targets match {@code needle} (already
     * lower-cased) - either the raw {@link TreeSyncPacket.RevealEntry#id()} (so e.g. searching
     * "iron_ingot" or "minecraft:iron_ingot" still hits even if resolution below fails/differs) or
     * the resolved display name from {@link #resolveUnlockRows} (so e.g. searching a localized item
     * name like "鉄インゴット" hits too). Reuses {@link #resolveUnlockRows} - the exact same
     * resolution {@link #drawUnlocksSection} renders - per the design doc's "同じ解決ロジックを...
     * 共通化" instruction, so a search hit and the detail panel's unlock list never disagree.
     */
    private boolean unlockMatch(TreeSyncPacket.NodeEntry node, String needle) {
        if (node.reveals().isEmpty()) {
            return false;
        }
        // §81: both halves (the raw ids and the resolved display names) are now one pre-lower-cased
        // string built once per tree sync - see {@link #unlockSearchTextCache} for why the old
        // per-frame resolution had to go.
        return unlockSearchText(node).contains(needle);
    }

    /**
     * Right column: the existing auto-laid-out graph (S6.6, layout math unchanged), clipped to the
     * region right of {@link #LEFT_PANEL_WIDTH} (and below {@link #CONTENT_TOP}) so panning never
     * lets nodes bleed into the left column. Returns the hovered node (if any) rather than rendering
     * its tooltip directly - the caller ({@link #render}) combines this with the grid list's hover
     * and renders one tooltip.
     *
     * <p><b>2026-08-16 third pass (bug 2 fix)</b>: the hover loop used to compute {@code
     * mouseInCanvas && drawNode(...)} - since {@code &&} short-circuits, {@link #drawNode} (which
     * unconditionally draws the node - it is not merely a hover test) was never even called once
     * the mouse left the canvas region, blanking the entire tree. {@code drawNode} is now always
     * called and {@code mouseInCanvas} is ANDed only against its returned hover flag afterwards.</p>
     *
     * <p><b>§27.2 (tree-tab removal, 2026-08-17)</b>: {@code nodes} is now either every synced node
     * (unfiltered) or a click-filter subset ({@link #filteredCanvasNodes}) - never a single tab's
     * nodes - so a {@code prerequisites} reference that used to be skipped as "outside the active
     * tab" now draws normally whenever both endpoints are in {@code nodes} (§27.2's "クラスタをまたぐ
     * 接続線は描画する" requirement - no special-casing needed, since {@code nodeIds} is simply
     * whatever's actually being rendered this call).</p>
     */
    private TreeSyncPacket.NodeEntry renderTreeCanvas(GuiGraphics graphics, int mouseX, int mouseY, Set<ResourceLocation> matched, List<TreeSyncPacket.NodeEntry> nodes) {
        boolean mouseInCanvas = mouseX >= LEFT_PANEL_WIDTH;
        Set<ResourceLocation> nodeIds = new HashSet<>();
        for (TreeSyncPacket.NodeEntry node : nodes) {
            nodeIds.add(node.id());
        }

        // §25.3: pre-pass to find the hovered node (if any) so the connection/node draw passes below
        // can dim non-ancestors and highlight the ancestor closure. Cheap at this node count (~130),
        // recomputed every frame, no caching (matches the design doc's stated assumption, §25.3).
        ResourceLocation hoveredId = null;
        if (mouseInCanvas) {
            for (TreeSyncPacket.NodeEntry node : nodes) {
                if (boxContains(node, mouseX, mouseY)) {
                    hoveredId = node.id();
                    break;
                }
            }
        }
        Set<ResourceLocation> ancestorHighlight = hoveredId != null ? ancestorsOf(hoveredId, nodeIds) : Set.of();

        graphics.enableScissor(LEFT_PANEL_WIDTH, CONTENT_TOP, width, height);

        for (TreeSyncPacket.NodeEntry node : nodes) {
            List<ResourceLocation> prereqs = node.prerequisites();
            for (int i = 0; i < prereqs.size(); i++) {
                ResourceLocation prereq = prereqs.get(i);
                if (!nodeIds.contains(prereq)) {
                    // Cross-tree soft dependency (design doc S18, an entirely unsynced tree) or a
                    // prereq outside the current click-filter subset - its layout position isn't
                    // meaningful alongside this node set, so skip the line.
                    continue;
                }
                TreeSyncPacket.NodeEntry prereqNode = ClientResearchTreeData.node(prereq);
                if (prereqNode == null) {
                    continue;
                }
                if (i == 0) {
                    // §25.2.1: prerequisites[0] is the primary parent - the solid tree edge.
                    drawConnection(graphics, prereqNode, node);
                } else {
                    // §25.2.1 point 5: prerequisites[1..] are "confluence" edges - dashed, drawn
                    // separately, and never affect layout position.
                    drawConfluenceConnection(graphics, prereqNode, node);
                }
            }
        }

        TreeSyncPacket.NodeEntry hovered = null;
        for (TreeSyncPacket.NodeEntry node : nodes) {
            boolean dimmedBySearch = matched != null && !matched.contains(node.id());
            boolean dimmedByHover = hoveredId != null && !node.id().equals(hoveredId) && !ancestorHighlight.contains(node.id());
            boolean dimmed = dimmedBySearch || dimmedByHover;
            boolean searchHighlight = matched != null && matched.contains(node.id());
            boolean ancestorHighlighted = ancestorHighlight.contains(node.id());
            // Bug 2 fix: always draw, only gate the *hover result* on mouseInCanvas.
            boolean hoveringBox = drawNode(graphics, node, mouseX, mouseY, dimmed, searchHighlight, ancestorHighlighted);
            // §81: FIRST match wins, matching the §25.3 pre-pass above, which breaks on its first
            // hit. This loop had no break, so the LAST overlapping node became `hovered` - with two
            // boxes overlapping (easy at high zoom, or across two clusters) the ancestor highlight
            // and the tooltip then described two different nodes.
            if (mouseInCanvas && hoveringBox && hovered == null) {
                hovered = node;
            }
        }

        graphics.disableScissor();
        return hovered;
    }

    /** §25.3 hover pre-pass hit-test, shared with {@link #drawNode}'s own (redundant but harmless) hover test. */
    private boolean boxContains(TreeSyncPacket.NodeEntry node, int mouseX, int mouseY) {
        int x = nodeScreenX(node);
        int y = nodeScreenY(node);
        int size = nodeSize();
        return mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
    }

    /**
     * §25.3: full ancestor closure of {@code start} via backward BFS through *all*
     * {@code prerequisites} entries (not just the primary/first one used for layout position,
     * §25.2.1) - "the shortest route to unlock this node" is exactly this set, since prerequisites
     * are AND-only (§6.1); a diamond-shaped dependency is simply visited once by the BFS regardless
     * of how many paths reach it. Restricted to {@code scopeIds} (the nodes actually being rendered -
     * every synced node, or the current click-filter subset) so a cross-tree soft dependency (§18) -
     * which has no meaningful position here - never gets pulled in. Does not include {@code start}
     * itself.
     */
    private Set<ResourceLocation> ancestorsOf(ResourceLocation start, Set<ResourceLocation> scopeIds) {
        Set<ResourceLocation> visited = new HashSet<>();
        Deque<ResourceLocation> queue = new ArrayDeque<>();
        queue.addLast(start);
        while (!queue.isEmpty()) {
            ResourceLocation id = queue.removeFirst();
            TreeSyncPacket.NodeEntry entry = ClientResearchTreeData.node(id);
            if (entry == null) {
                continue;
            }
            for (ResourceLocation prereq : entry.prerequisites()) {
                if (!scopeIds.contains(prereq)) {
                    continue;
                }
                if (visited.add(prereq)) {
                    queue.addLast(prereq);
                }
            }
        }
        return visited;
    }

    /**
     * §25.4: nodes in {@code scopeNodes} whose {@code prerequisites} directly reference {@code id}
     * (1-hop only - "取ると取れるようになる候補", not any further transitive dependents).
     */
    private Set<ResourceLocation> directDependentsOf(ResourceLocation id, List<TreeSyncPacket.NodeEntry> scopeNodes) {
        Set<ResourceLocation> result = new HashSet<>();
        for (TreeSyncPacket.NodeEntry n : scopeNodes) {
            if (n.prerequisites().contains(id)) {
                result.add(n.id());
            }
        }
        return result;
    }

    /**
     * §25.4/§27: filters {@code treeNodes} down to {@code node}'s ancestor closure + itself + direct
     * dependents, preserving {@code treeNodes}' iteration order. Only ever called once
     * {@link #filterLayout} has already been (re)computed for this exact subset by
     * {@link #handleGridCardFilterClick} - the positions actually used to render these nodes come
     * from {@link #filterLayout} (via {@link #rowOf}/{@link #columnOf}), not from this method.
     */
    private List<TreeSyncPacket.NodeEntry> filteredCanvasNodes(TreeSyncPacket.NodeEntry node, List<TreeSyncPacket.NodeEntry> treeNodes) {
        Set<ResourceLocation> visible = filterSubsetIds(node, treeNodes);
        List<TreeSyncPacket.NodeEntry> result = new ArrayList<>();
        for (TreeSyncPacket.NodeEntry n : treeNodes) {
            // §81: and only when filterLayout actually placed it. ResearchTreeLayout#computeSubset is
            // not guaranteed to return a position for every id handed to it (an unreachable or
            // cycle-bound node can be dropped), and a node with no position falls back through
            // rowOf/columnOf to its synced full-tree coordinates - i.e. it would be drawn somewhere
            // far outside the compact subset. Leaving it out of the filtered view is the honest
            // answer, and it also keeps the click hit-testing (currentCanvasNodes) consistent with
            // what is on screen.
            if (visible.contains(n.id()) && (filterLayout == null || filterLayout.containsKey(n.id()))) {
                result.add(n);
            }
        }
        return result;
    }

    /** §81: the click-filter subset of {@code node} - its ancestor closure, itself and its direct
     * dependents. Extracted so {@link #filteredCanvasNodes}, {@link #buildFilterLayout} and
     * {@link #handleGridCardFilterClick} cannot disagree about what the subset is. */
    private Set<ResourceLocation> filterSubsetIds(TreeSyncPacket.NodeEntry node, List<TreeSyncPacket.NodeEntry> treeNodes) {
        Set<ResourceLocation> scopeIds = new HashSet<>();
        for (TreeSyncPacket.NodeEntry n : treeNodes) {
            scopeIds.add(n.id());
        }
        Set<ResourceLocation> visible = new HashSet<>(ancestorsOf(node.id(), scopeIds));
        visible.add(node.id());
        visible.addAll(directDependentsOf(node.id(), treeNodes));
        return visible;
    }

    /**
     * §81: computes the compact subset layout for {@code node}, or {@code null} when no usable layout
     * came back. Shared by the filter click ({@link #handleGridCardFilterClick}) and the re-sync
     * rebuild in {@link #render}.
     *
     * <p>Defensive about {@link ResearchTreeLayout#computeSubset}'s result on purpose: the caller
     * must not assume every id it passed in comes back with a position (a cycle or an unreachable
     * node can be dropped there - and the fix for that lives in {@code ResearchTreeLayout}, not
     * here). A layout that does not even place the clicked node is useless, so it is reported as
     * {@code null} and the filter is simply not entered, rather than entered with the clicked node
     * drawn at its old full-tree position.</p>
     */
    private Map<ResourceLocation, ResearchTreeLayout.Position> buildFilterLayout(TreeSyncPacket.NodeEntry node) {
        List<TreeSyncPacket.NodeEntry> scopeNodes = currentTreeNodes();
        if (!scopeNodes.contains(node)) {
            return null;
        }
        Set<ResourceLocation> visible = filterSubsetIds(node, scopeNodes);
        Map<ResourceLocation, ResearchTreeLayout.Position> layout;
        try {
            layout = ResearchTreeLayout.computeSubset(
                    visible,
                    id -> {
                        TreeSyncPacket.NodeEntry n = ClientResearchTreeData.node(id);
                        return n != null ? n.prerequisites() : List.of();
                    },
                    id -> {
                        TreeSyncPacket.NodeEntry n = ClientResearchTreeData.node(id);
                        return n != null ? n.sortHint() : 0;
                    });
        } catch (RuntimeException e) {
            // §81: a malformed subset (a prerequisite cycle, a node the depth walk never reaches)
            // can still make computeSubset throw - that is a bug in ResearchTreeLayout and is being
            // fixed there, but this is reached from mouseClicked AND, since §81, from render, so an
            // escaping exception would take the whole game down over a cosmetic view filter.
            // Declining the filter is the safe degradation.
            LOGGER.warn("Subset layout for {} failed; click-filter not applied", node.id(), e);
            return null;
        }
        if (layout == null || layout.get(node.id()) == null) {
            return null;
        }
        return layout;
    }

    /**
     * §25.4/§27 "案B": fits the camera (pan + the spacing-scale {@link #zoom}) to the bounding box of
     * {@code visibleIds}' positions in {@code layout} (the freshly-recomputed compact subset layout,
     * §25.6 "案B" - unlike the old "案A", this is never the cached full-tree/cluster coordinates).
     */
    private void applyFilterAutoFit(Set<ResourceLocation> visibleIds, Map<ResourceLocation, ResearchTreeLayout.Position> layout) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        boolean any = false;
        for (ResourceLocation id : visibleIds) {
            ResearchTreeLayout.Position p = layout.get(id);
            if (p == null) {
                continue;
            }
            any = true;
            double wx = p.row() * SIBLING_SPACING;
            double wy = p.column() * GENERATION_SPACING;
            minX = Math.min(minX, wx);
            maxX = Math.max(maxX, wx + NODE_SIZE);
            minY = Math.min(minY, wy);
            maxY = Math.max(maxY, wy + NODE_SIZE);
        }
        if (!any) {
            return;
        }
        double bboxW = Math.max(1, maxX - minX);
        double bboxH = Math.max(1, maxY - minY);
        int viewportW = Math.max(1, width - LEFT_PANEL_WIDTH);
        int viewportH = Math.max(1, height - CONTENT_TOP);
        int padding = 32;
        double fitZoomX = (viewportW - padding * 2) / bboxW;
        double fitZoomY = (viewportH - padding * 2) / bboxH;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.min(fitZoomX, fitZoomY)));

        double centerWX = (minX + maxX) / 2.0;
        double centerWY = (minY + maxY) / 2.0;
        panX = LEFT_PANEL_WIDTH + viewportW / 2.0 - centerWX * zoom;
        panY = CONTENT_TOP + viewportH / 2.0 - centerWY * zoom;
    }

    /** §27/§25.6 "案B": {@code node}'s generation/depth - {@link #filterLayout}'s recomputed compact
     * position when a click-filter is active and covers this node, else the synced full-tree/cluster
     * {@link TreeSyncPacket.NodeEntry#column()}. */
    private int columnOf(TreeSyncPacket.NodeEntry node) {
        int[] moving = edit.slotOverride(node.id());
        if (moving != null && filterLayout == null) {
            return moving[1];
        }
        if (filterLayout != null) {
            ResearchTreeLayout.Position p = filterLayout.get(node.id());
            if (p != null) {
                return p.column();
            }
        }
        return node.column();
    }

    /** @see #columnOf(TreeSyncPacket.NodeEntry) - the row/horizontal-position counterpart. */
    private int rowOf(TreeSyncPacket.NodeEntry node) {
        int[] moving = edit.slotOverride(node.id());
        if (moving != null && filterLayout == null) {
            return moving[0];
        }
        if (filterLayout != null) {
            ResearchTreeLayout.Position p = filterLayout.get(node.id());
            if (p != null) {
                return p.row();
            }
        }
        return node.row();
    }

    private int nodeScreenX(TreeSyncPacket.NodeEntry node) {
        // §25.2.2 axis swap: "row" (the layout's centered horizontal position within a generation)
        // now drives the screen's X axis.
        return (int) Math.round(panX + rowOf(node) * SIBLING_SPACING * zoom);
    }

    private int nodeScreenY(TreeSyncPacket.NodeEntry node) {
        // §25.2.2 axis swap: "column" (the layout's generation/depth) now drives the screen's Y axis,
        // so the tree grows downward instead of rightward.
        return (int) Math.round(panY + columnOf(node) * GENERATION_SPACING * zoom);
    }

    /** §25.4: node box size scaled by {@link #zoom} - the item icon itself stays a fixed 16x16 (see {@link #drawNode}). */
    private int nodeSize() {
        return Math.max(8, (int) Math.round(NODE_SIZE * zoom));
    }

    /**
     * §81: keeps {@link #panX}/{@link #panY} within a range where at least {@link #PAN_KEEP_VISIBLE}
     * pixels of the current canvas node set's bounding box still overlap the canvas viewport. Until
     * now panning was unbounded, so a single long drag flung the whole tree off screen with no way
     * back short of closing and reopening the GUI - there is no scrollbar, no minimap and no "fit"
     * control on this canvas.
     *
     * <p>Run once per frame from {@link #render} (after {@code currentCanvasNodes} is known, since the
     * bounding box is the clamp), so it also catches a pan produced by the auto-fit or the zoom path
     * and not just by a drag. A range that comes out empty - which cannot happen for a viewport wider
     * than {@code 2 * PAN_KEEP_VISIBLE}, but is cheap to guard - is left alone rather than snapped to
     * an arbitrary end of it.</p>
     *
     * @see #resetView() the escape hatch for a view that is already lost (e.g. saved from an older
     *      build), bound to HOME
     */
    private void clampPan() {
        List<TreeSyncPacket.NodeEntry> nodes = currentCanvasNodes;
        if (nodes.isEmpty()) {
            return;
        }
        double minWorldX = Double.MAX_VALUE;
        double maxWorldX = -Double.MAX_VALUE;
        double minWorldY = Double.MAX_VALUE;
        double maxWorldY = -Double.MAX_VALUE;
        for (TreeSyncPacket.NodeEntry node : nodes) {
            // The same world->screen terms nodeScreenX/nodeScreenY add panX/panY to.
            double worldX = rowOf(node) * SIBLING_SPACING * zoom;
            double worldY = columnOf(node) * GENERATION_SPACING * zoom;
            minWorldX = Math.min(minWorldX, worldX);
            maxWorldX = Math.max(maxWorldX, worldX);
            minWorldY = Math.min(minWorldY, worldY);
            maxWorldY = Math.max(maxWorldY, worldY);
        }
        int size = nodeSize();
        // Lower bound: the box's right edge may not be dragged left of (viewport left + margin).
        // Upper bound: the box's left edge may not be dragged right of (viewport right - margin).
        double lowX = LEFT_PANEL_WIDTH + PAN_KEEP_VISIBLE - maxWorldX - size;
        double highX = width - PAN_KEEP_VISIBLE - minWorldX;
        if (lowX <= highX) {
            panX = Math.max(lowX, Math.min(highX, panX));
        }
        double lowY = CONTENT_TOP + PAN_KEEP_VISIBLE - maxWorldY - size;
        double highY = height - PAN_KEEP_VISIBLE - minWorldY;
        if (lowY <= highY) {
            panY = Math.max(lowY, Math.min(highY, panY));
        }
    }

    /**
     * §81: puts the camera back where opening the screen puts it - the companion to {@link #clampPan}
     * for a view the player has already lost track of. Bound to HOME in {@link #keyPressed} rather
     * than given a button, since a button would need a new lang string and the screen's own
     * gui-standards budget for controls is spent.
     *
     * <p>With a click-filter active the "initial position" of the full tree means nothing (the subset
     * has its own freshly computed coordinate space), so this re-runs that subset's auto-fit
     * instead.</p>
     */
    private void resetView() {
        if (filterNodeId != null && filterLayout != null) {
            applyFilterAutoFit(filterLayout.keySet(), filterLayout);
            return;
        }
        zoom = 1.0;
        panX = LEFT_PANEL_WIDTH + 40;
        panY = 40;
    }

    /** §25.2.1: the solid primary-parent connector - a vertical "elbow" (parent bottom-center -> child top-center). */
    private void drawConnection(GuiGraphics graphics, TreeSyncPacket.NodeEntry from, TreeSyncPacket.NodeEntry to) {
        int size = nodeSize();
        int x1 = nodeScreenX(from) + size / 2;
        int y1 = nodeScreenY(from) + size;
        int x2 = nodeScreenX(to) + size / 2;
        int y2 = nodeScreenY(to);
        int color = 0xFF808080;
        int midY = (y1 + y2) / 2;
        graphics.fill(x1, y1, x1 + 1, midY + 1, color);
        graphics.fill(Math.min(x1, x2), midY, Math.max(x1, x2) + 1, midY + 1, color);
        graphics.fill(x2, midY, x2 + 1, y2 + 1, color);
    }

    /** §25.2.1 point 5: a "confluence" edge (prerequisites[1..]) - a dashed straight line between node centers. */
    private void drawConfluenceConnection(GuiGraphics graphics, TreeSyncPacket.NodeEntry from, TreeSyncPacket.NodeEntry to) {
        int size = nodeSize();
        int x1 = nodeScreenX(from) + size / 2;
        int y1 = nodeScreenY(from) + size / 2;
        int x2 = nodeScreenX(to) + size / 2;
        int y2 = nodeScreenY(to) + size / 2;
        drawDashedLine(graphics, x1, y1, x2, y2, 0xFF6FA8DC);
    }

    /** Hand-rolled dashed straight line (GuiGraphics has no native dash support) - alternating {@code dash}/{@code gap} segments. */
    private void drawDashedLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < 1) {
            return;
        }
        double stepX = dx / length;
        double stepY = dy / length;
        double dash = 4;
        double gap = 3;
        double pos = 0;
        boolean draw = true;
        while (pos < length) {
            double segment = draw ? dash : gap;
            double end = Math.min(length, pos + segment);
            if (draw) {
                int sx = (int) Math.round(x1 + stepX * pos);
                int sy = (int) Math.round(y1 + stepY * pos);
                int ex = (int) Math.round(x1 + stepX * end);
                int ey = (int) Math.round(y1 + stepY * end);
                graphics.fill(Math.min(sx, ex), Math.min(sy, ey), Math.max(sx, ex) + 1, Math.max(sy, ey) + 1, color);
            }
            pos = end;
            draw = !draw;
        }
    }

    private NodeState stateOf(TreeSyncPacket.NodeEntry node) {
        // §71 (F-7): "unlocked" stopped being the same thing as "finished" - a levelled node counts
        // as unlocked from its first level onward (that is what releases its locks/reveals and its
        // dependants) while remaining researchable. Only a node with no level left is UNLOCKED here;
        // one with levels to go falls through and is coloured SELECTED/REACHABLE like any other
        // researchable node, which is also what re-enables the detail panel's action button for it.
        if (ClientResearchProgress.isUnlocked(node.id()) && !ClientResearchProgress.hasRemainingLevel(node)) {
            return NodeState.UNLOCKED;
        }
        boolean reachable = node.prerequisites().stream().allMatch(ClientResearchProgress::isUnlocked);
        if (!reachable) {
            // §68 (F-1): "blocked" and "merely waiting its turn behind something already queued" are
            // two very different things to a player deciding what to do next - see
            // ClientResearchProgress#waitingOnQueue for how the second is recognised.
            return ClientResearchProgress.waitingOnQueue(node.id()) ? NodeState.QUEUED : NodeState.LOCKED;
        }
        if (node.id().equals(ClientResearchProgress.selectedNode())) {
            return NodeState.SELECTED;
        }
        return NodeState.REACHABLE;
    }

    private int backgroundColorFor(NodeState state) {
        return switch (state) {
            case LOCKED -> 0xFF3A3A3A;
            // §68 (F-1): a desaturated dark orange - the only warm fill in the palette (grey /
            // grey / green / blue), so "waiting" reads at a glance without a legend, while staying
            // dark enough for the white 16x16 item icon and the corner badges to sit on top of it.
            // Deliberately much darker than the amber/gold *outlines* already in use (queue head,
            // JEI focus, drag caret, ancestor highlight) so a fill is never mistaken for an outline.
            case QUEUED -> 0xFF8A5A18;
            case REACHABLE -> 0xFF5A5A5A;
            case SELECTED -> 0xFF2A6F2A;
            case UNLOCKED -> 0xFF1F4F8F;
        };
    }

    /** Text color for the detail panel's state line - brighter siblings of {@link #backgroundColorFor}. */
    private int stateTextColorFor(NodeState state) {
        return switch (state) {
            case LOCKED -> 0xFFAAAAAA;
            case QUEUED -> 0xFFFFAA00;
            case REACHABLE -> 0xFFFFFFFF;
            case SELECTED -> 0xFF80FF80;
            case UNLOCKED -> 0xFF66B2FF;
        };
    }

    private Component stateLabel(NodeState state) {
        return switch (state) {
            case LOCKED -> Component.translatable("gui.research_lib.state.locked");
            case QUEUED -> Component.translatable("gui.research_lib.state.queued");
            case REACHABLE -> Component.translatable("gui.research_lib.state.reachable");
            case SELECTED -> Component.translatable("gui.research_lib.state.selected");
            case UNLOCKED -> Component.translatable("gui.research_lib.state.unlocked");
        };
    }

    /**
     * §81 (レビュー「秒表記が整数除算で 0 になる」): ticks -&gt; seconds, to one decimal place.
     * {@code processingTicks / 20} is an int division, so every {@code processing_ticks} below 20 -
     * a perfectly ordinary value for a cheap early research - printed as「0秒×N回」. One decimal is
     * the coarsest format that keeps 1..19 ticks distinguishable from zero.
     */
    private static String formatSeconds(int ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
    }

    /** §81: "this node has nothing left to research" - the same test {@link #stateOf} uses for
     * {@link NodeState#UNLOCKED}, named so the cost lines can suppress their progress counter for it. */
    private static boolean researchFinished(TreeSyncPacket.NodeEntry node) {
        return ClientResearchProgress.isUnlocked(node.id()) && !ClientResearchProgress.hasRemainingLevel(node);
    }

    /** Compact "1.2k"-style formatting for cost/currency amounts shown in the badge and tooltip. */
    private static String formatAmount(long amount) {
        if (amount >= 1_000_000) {
            return (amount / 1_000_000) + "M";
        }
        if (amount >= 1_000) {
            return (amount / 1_000) + "k";
        }
        return String.valueOf(amount);
    }

    /**
     * Cost-completion ratio for {@code node}, computed from that node's own progress only
     * (S6.3/S6.8: never derived from any other node's progress). Returns 0 for a trigger node (no
     * cost) or a node with no cost entries. Shared by the canvas node box and the grid cell badge.
     */
    /**
     * §68 (F-5): one top-right corner badge a node has earned, together with the tooltip line that
     * explains its glyph. Factorio uses that corner for a single "∞" on infinite technologies; here
     * it is generalised into a short, priority-ordered list so the compact 24-32px cards can flag
     * the structural oddities that are otherwise invisible until the node is selected.
     *
     * <p>Extension point: a new badge kind is one more {@code add(...)} in {@link #nodeLegends} (plus a
     * lang key) - nothing else in the render path needs touching, which is exactly what the planned
     * F-7 "∞ for levelled research" badge will use. {@code legend} carries the meaning, and
     * {@link #renderNodeTooltip} prefixes it with {@code [glyph]} so glyph and meaning can never
     * drift apart.</p>
     */
    private record NodeBadge(String glyph, int textColor, int backgroundColor, Component legend) {
    }

    /** §71 (F-7): the levelled/infinite badge's chip colour - a saturated blue, deliberately unlike
     * the trigger purple, the action-lock red and the multi-pack teal already in the strip. */
    private static final int BADGE_LEVEL_COLOR = 0xFF2060C0;

    /**
     * §68 (F-5), §74: {@code node}'s markers, highest priority first. Since §74 only the first
     * one (the infinity marker, when the node has it) is drawn on the card; the rest live on in the
     * hover tooltip.
     *
     * <p>Priority order and why: (1) a trigger node behaves completely differently (it can never be
     * queued or clicked into research at all, §6.10), so that has to survive the cap; (2) an action
     * lock is the one reveal kind with no recipe/JEI representation anywhere else, so a node that
     * gates plain actions is otherwise indistinguishable from an ordinary one; (3) the science-pack
     * count is quantitative, useful but the least surprising, and mutually exclusive with (1)
     * anyway (a trigger node has no cost).</p>
     */
    /**
     * §70 (F-6, 2026-09-10): the one-line "how does this node unlock" hint for a trigger node,
     * named by the trigger type itself ({@code ResearchTriggerCondition#hintTranslationKey}, synced
     * through {@code TreeSyncPacket.NodeEntry#triggerHint}). Before F-6 every trigger node showed
     * the same craft/pickup sentence, which became wrong as soon as mine/kill/smelt/place/dimension
     * triggers existed. Falls back to the generic, action-agnostic sentence for a node synced by an
     * older server or by a third-party trigger type that ships no string of its own.
     */
    private Component triggerHint(TreeSyncPacket.NodeEntry node) {
        String key = node.triggerHint();
        return Component.translatable(key == null || key.isEmpty() ? "research_lib.tooltip.trigger_unlock" : key);
    }

    private List<NodeBadge> nodeLegends(TreeSyncPacket.NodeEntry node) {
        return nodeLegends(node, ClientResearchProgress.currentLevel(node));
    }

    /**
     * §74 (2026-09-28, ユーザー要望「右上の文字は無限のみ残してください」): what is actually <b>drawn</b>
     * in the top-right corner - now the infinity marker and nothing else. Everything the strip used
     * to carry has a better home:
     * <ul>
     *   <li>the finite level number moved to the card's bottom-left, Factorio-style (§74/§B);</li>
     *   <li>the required-pack count is superseded by the bottom-left pack strip, which shows the
     *       packs themselves rather than how many there are;</li>
     *   <li>"T" (trigger) and "A" (action lock) survive as the tooltip lines they always generated -
     *       see {@link #nodeLegends}, which still returns the whole list.</li>
     * </ul>
     */
    private List<NodeBadge> badgesOf(TreeSyncPacket.NodeEntry node, int level) {
        for (NodeBadge badge : nodeLegends(node, level)) {
            if (badge.glyph().equals("\u221E")) {
                return List.of(badge);
            }
        }
        return List.of();
    }

    /**
     * §68 (F-5), renamed by §74: every marker {@code node} earns <em>as a tooltip line</em>. This is
     * the full list it always was; {@link #badgesOf} now picks the single one that is also drawn on
     * the card, so removing a chip from the card can never silently remove its explanation too.
     */
    private List<NodeBadge> nodeLegends(TreeSyncPacket.NodeEntry node, int level) {
        List<NodeBadge> badges = new ArrayList<>();
        // §71 (F-7): the levelled-research badge sits ahead of everything else, exactly where §68's
        // comment reserved it. Factorio puts "∞" in this corner for its infinite technologies; a
        // finite levelled node gets the level it is on instead, since "which of the three levels am
        // I looking at" is the equivalent question there. Highest priority because a node that can
        // be researched repeatedly behaves differently from every other card on the screen.
        if (node.levels().isPresent()) {
            var levels = node.levels().get();
            if (levels.infinite()) {
                badges.add(new NodeBadge("\u221E", 0xFFFFFFFF, BADGE_LEVEL_COLOR,
                        Component.translatable("gui.research_lib.badge.infinite_research", level)));
            } else {
                badges.add(new NodeBadge(String.valueOf(Math.min(9, level)), 0xFFFFFFFF, BADGE_LEVEL_COLOR,
                        Component.translatable("gui.research_lib.badge.levelled_research", level, levels.maxLevel())));
            }
        }
        if (node.trigger()) {
            badges.add(new NodeBadge("T", 0xFFFFFFFF, 0xFF7B4FBF, triggerHint(node)));
        }
        if (node.reveals().stream().anyMatch(r -> r.kind() == TreeSyncPacket.RevealKind.ACTION)) {
            badges.add(new NodeBadge("A", 0xFFFFFFFF, 0xFFB03030,
                    Component.translatable("gui.research_lib.badge.action_lock")));
        }
        int packs = node.scienceCost().map(sc -> sc.packs().size()).orElse(0);
        if (packs > 1) {
            badges.add(new NodeBadge(String.valueOf(Math.min(9, packs)), 0xFFFFFFFF, 0xFF1F7A7A,
                    Component.translatable("gui.research_lib.badge.science_packs", packs)));
        }
        return badges;
    }

    /**
     * §74 (2026-09-28, ユーザー要望「カードとノードの左下に使用するパックをすべて表示するようにしてください」):
     * the science packs {@code node} requires, as the item stacks to draw along the bottom-left of
     * its card. Before §74 a card said only <em>how many</em> packs a node needed, and only when it
     * needed more than one - so the single most useful thing about a Factorio technology card,
     * "which science do I need for this", was invisible until the node was selected.
     *
     * <p>Resolved entirely from data the client already has: {@code science_pack_cost.packs} names
     * {@code research_conversion} ids, and {@code TreeSyncPacket.ConversionEntry} already carries
     * each one's representative item. Nothing new is synced.</p>
     */
    private List<ItemStack> packIconsOf(TreeSyncPacket.NodeEntry node) {
        if (node.scienceCost().isEmpty()) {
            return List.of();
        }
        List<ItemStack> icons = new ArrayList<>();
        for (ResourceLocation packId : node.scienceCost().get().packs()) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(packId);
            if (conversion != null && conversion.item().isPresent()) {
                icons.add(new ItemStack(BuiltInRegistries.ITEM.get(conversion.item().get())));
            }
        }
        return icons;
    }

    /**
     * §74: the level number drawn in the card's bottom-left corner, or {@code null} for a node with
     * no {@code levels} at all. This is where the finite-level chip removed from the top-right
     * corner went, and it is also drawn for an infinite node - the corner's "∞" says the research
     * never ends, the number says which iteration this card stands for (exactly the pairing Factorio
     * shows).
     */
    private String levelTextOf(TreeSyncPacket.NodeEntry node, int level) {
        return node.levels().isPresent() ? String.valueOf(level) : null;
    }

    /** §72: level-explicit variant, used by the queue cards. */
    private List<IconGridCell.CornerBadge> badgeCells(TreeSyncPacket.NodeEntry node, int level) {
        List<IconGridCell.CornerBadge> cells = new ArrayList<>();
        for (NodeBadge badge : badgesOf(node, level)) {
            cells.add(new IconGridCell.CornerBadge(badge.glyph(), badge.textColor(), badge.backgroundColor()));
        }
        return cells;
    }

    /**
     * §68 (F-8): the fraction of {@code node}'s own cost it has already banked, for the card
     * progress ring. ResearchLib has always retained per-node progress when the queue moves on
     * (§6.3/§74 {@code scienceWork}, Factorio's "switching technologies keeps each one's progress"),
     * but nothing in the UI ever said so - a node abandoned at 4/10 cycles looked exactly like an
     * untouched one.
     *
     * <p>Reads the §42 cycle counter for a {@code science_pack_cost} node and falls back to
     * {@code ClientResearchProgress#progressRatio}, which covers both cost models, so the ring and
     * same ring. Returns 0 for trigger nodes (no cost to make progress on) and for already-unlocked
     * ones (a full ring on every completed node would be pure noise - the blue fill already says
     * "done").</p>
     */
    private double retainedProgressRatio(TreeSyncPacket.NodeEntry node) {
        // §71 (F-7): a levelled node that still has levels left keeps its ring - it is exactly the
        // "half-finished research you walked away from" case the ring exists for, and suppressing it
        // just because level 1 is done would hide the progress of every level after the first.
        if (node.trigger() || (ClientResearchProgress.isUnlocked(node.id()) && !ClientResearchProgress.hasRemainingLevel(node))) {
            return 0;
        }
        // §69 (F-3): the ratio itself moved to ClientResearchProgress#progressRatio so the HUD's
        // progress bar and this ring are computed by the same code; only the "which nodes get a
        // ring at all" rule above stays here, because it is a decision about this screen's cards.
        return ClientResearchProgress.progressRatio(node);
    }

    /** §68 (F-8): green while this node is the one actually being worked on, cool grey-blue for
     * progress that is merely retained - the two colours the pre-§68 canvas progress bar used. */
    private int progressRingColor(TreeSyncPacket.NodeEntry node) {
        return node.id().equals(ClientResearchProgress.selectedNode()) ? 0xFF80FF80 : 0xFF9FB8CC;
    }

    /**
     * §72: the ring for a card that stands for one specific level. Banked cycles belong to the level
     * currently in progress, so only the card representing that level draws a ring - the second and
     * third cards of a node queued three times are levels nobody has started, and giving them the
     * same ring would say three levels are each 40% done.
     */
    private double retainedProgressRatio(TreeSyncPacket.NodeEntry node, int level) {
        return level == ClientResearchProgress.currentLevel(node) ? retainedProgressRatio(node) : 0;
    }

    /** @return true if {@code mouseX}/{@code mouseY} is over this node's box. */
    private boolean drawNode(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY, boolean dimmed, boolean searchHighlight,
                              boolean ancestorHighlighted) {
        int x = nodeScreenX(node);
        int y = nodeScreenY(node);
        int size = nodeSize();
        NodeState state = stateOf(node);
        graphics.fill(x, y, x + size, y + size, backgroundColorFor(state));

        boolean hovering = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
        if (hovering) {
            drawBorder(graphics, x, y, size, 0xFFFFFFFF, 1);
        }
        if (node.id().equals(focusNodeId)) {
            // Highlights the node this screen was opened to focus on (S12.2 JEI recipe-lock button).
            drawBorder(graphics, x, y, size, 0xFFFFD700, 2);
        }
        if (searchHighlight) {
            // S15.4: a distinct cyan border for search-box matches (kept visually separate from the
            // gold JEI-focus border above - both can be shown on the same node simultaneously).
            drawBorder(graphics, x, y, size, 0xFF00E5FF, 2);
        }
        if (ancestorHighlighted) {
            // §25.3: hover ancestor-highlight - a distinct orange border for nodes on the hovered
            // node's "shortest route" (its full prerequisite closure), kept visually separate from
            // the search/JEI-focus borders above so all three can coexist unambiguously.
            drawBorder(graphics, x, y, size, 0xFFFFA500, 2);
        }
        if (node.id().equals(selectedNodeId)) {
            // §81 (実機レビュー「キャンバス上で今どれを選んでいるか分からない」): the §30 selection -
            // what the detail panel is describing - had no mark on the canvas at all, only on the
            // grid side. A 2px light-violet outline: the one hue not already spoken for here (white =
            // hover, gold = JEI focus, cyan = search hit, orange = ancestor), drawn last so it wins
            // the overlap when a node is selected and highlighted at the same time.
            drawBorder(graphics, x, y, size, 0xFFC080FF, 2);
        }

        // §81: the icon stack, the badge cells and the pack strip all come from the per-sync caches
        // now - this is the per-frame hot loop (every node, every frame) the review flagged.
        // §81: offset clamped at 0, as in IconGridCell#draw - at MIN_ZOOM the box is 12px and
        // (12 - 16) / 2 = -2 hung the fixed 16px icon 2px outside the node frame on every side.
        int iconOffset = Math.max(0, (size - 16) / 2);
        graphics.renderItem(iconStackOf(node), x + iconOffset, y + iconOffset);

        // §68 (F-5/F-8): the canvas box draws its own scaled square rather than going through
        // IconGridCell#draw (its cells are a fixed 32px), so it calls the two decoration helpers
        // directly - same pixels, same priority order, same ratio source as the grid and queue cards.
        int currentLevel = ClientResearchProgress.currentLevel(node);
        IconGridCell.drawCornerBadges(graphics, font, x, y, size, badgeCellsCached(node, currentLevel));
        // §74: the bottom-left level number + required-pack strip, same primitive the grid and queue
        // cards go through, so all three card surfaces stay pixel-identical.
        IconGridCell.drawBottomStrip(graphics, font, x, y, size,
                levelTextOf(node, currentLevel), packIcons(node));
        // §68 (F-8) replaces the pre-§68 bottom progress bar: that bar was driven by the currency ratio only,
        // so it was permanently invisible for every §42 science_pack_cost node (their cost() list is
        // empty), and it was drawn only for SELECTED/REACHABLE, hiding exactly the "abandoned
        // half-done research" case this feature exists to surface. The ring covers both.
        IconGridCell.drawProgressRing(graphics, x, y, size, retainedProgressRatio(node), progressRingColor(node));

        if (dimmed) {
            // S15.4: non-matching nodes are dimmed (not hidden) via a translucent overlay.
            // §81: through the shared primitive, which lifts the veil to z=300 - at z=0 it lost the
            // depth test against the node's own item icon (z=150), so a dimmed node kept a fully
            // lit item floating over a darkened frame (実機「検索すると枠だけ消えてアイテムだけ
            // 明るく浮く」).
            IconGridCell.drawDimmedOverlay(graphics, x, y, size);
        }

        return hovering;
    }

    /** Shared 1px/2px outline helper for hover/JEI-focus/search-highlight borders (canvas + grid). */
    private void drawBorder(GuiGraphics graphics, int x, int y, int size, int color, int thickness) {
        graphics.fill(x - thickness, y - thickness, x + size + thickness, y, color);
        graphics.fill(x - thickness, y + size, x + size + thickness, y + size + thickness, color);
        graphics.fill(x - thickness, y - thickness, x, y + size + thickness, color);
        graphics.fill(x + size, y - thickness, x + size + thickness, y + size + thickness, color);
    }

    /**
     * Hover tooltip shared by the canvas node box and the grid cell (S6.10 trigger-node hint
     * included). 2026-08-16 second pass: now also lists the state and, for non-trigger nodes, a
     * per-currency cost breakdown - the grid cells are icon-only so this is the only place a
     * hovered node's full cost is visible outside the (possibly-empty) detail panel selection.
     *
     * <p>§40 (2026-08-19, user request: "ホバーした時に出る簡易ツールチップにも、解禁されるものの表示を
     * 追加してください"): now also appends the same "what this node unlocks" rows {@link
     * #drawUnlocksSection} shows in the detail panel (same {@link #resolveUnlockRows} resolution;
     * §58: the cap/overflow line is now tooltip-only, see {@link #TOOLTIP_MAX_UNLOCK_ROWS} - the
     * detail panel scrolls instead), with a clickable JEI-jump per RECIPE
     * row exactly like {@link #handleDetailPanelClick}'s (see {@link #handleTooltipUnlockClick}).
     * Vanilla's {@code GuiGraphics#renderComponentTooltip} only draws text (no item icons, no way to
     * hook click targets into it), so this method now self-draws the whole tooltip box instead -
     * background/border/position-clamping logic modeled on vanilla's own tooltip look, text lines
     * measured/positioned the same way vanilla would, with the icon+text unlock rows appended using
     * the exact same small-icon drawing pattern {@link #drawUnlockCell} already uses in the detail
     * panel.</p>
     *
     * <p>{@code stickyContinuation} is {@code true} when this call is a §40 "sticky hover"
     * continuation (the cursor left {@code node}'s box/cell but is still within the tooltip's own
     * last-drawn rect, see {@link #stickyTooltipNodeId}) rather than a fresh direct hover - in that
     * case the box is redrawn frozen at its previous position ({@link #tooltipRect}) instead of
     * re-anchoring to the current {@code mouseX}/{@code mouseY}, which is what lets the cursor
     * actually reach the tooltip and click one of its rows without the box fleeing out from under
     * it.</p>
     */
    private void renderNodeTooltip(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY, boolean stickyContinuation) {
        tooltipUnlockHitboxes.clear();

        List<Component> headerLines = new ArrayList<>();
        headerLines.add(Component.translatable(node.title()));
        // §73: a tooltip raised by a queue card describes THAT entry - only the head entry is the
        // one being researched, so the 2nd/3rd card of a node queued three times must not say 研究中.
        NodeState tooltipState = stateOf(node);
        if (tooltipState == NodeState.SELECTED && hoveredQueueIndex > 0) {
            tooltipState = NodeState.REACHABLE;
        }
        headerLines.add(stateLabel(tooltipState).copy().withStyle(ChatFormatting.GRAY));
        // §68 (F-5): one line per corner badge actually drawn on this node's cards, prefixed with
        // that badge's own glyph so the 7px chip is self-explanatory on first hover. The trigger
        // badge's legend *is* the pre-§68 "research_lib.tooltip.trigger_unlock" sentence, so the
        // trigger branch below no longer repeats it.
        // §72: when the hover came from a queue card, everything level-dependent below describes
        // THAT entry's level; otherwise it describes the level currently in progress.
        int tooltipLevel = hoveredQueueLevel > 0 ? hoveredQueueLevel : ClientResearchProgress.currentLevel(node);
        List<NodeBadge> badges = nodeLegends(node, tooltipLevel); // §74: the full list, card or not
        for (NodeBadge badge : badges) {
            headerLines.add(Component.literal("[" + badge.glyph() + "] ").append(badge.legend()).withStyle(ChatFormatting.GRAY));
        }
        Component levelLine = levelLine(node, tooltipLevel); // §71 (F-7), §72 level-explicit
        if (levelLine != null) {
            headerLines.add(levelLine);
        }
        // §72: the 🔁 chip's meaning, spelled out on the card that carries it.
        if (hoveredQueueLevel > 0 && node.levels().map(l -> l.infinite()).orElse(false)) {
            headerLines.add(Component.translatable(ClientResearchProgress.isRepeat(node.id())
                    ? "gui.research_lib.queue_repeat.on" : "gui.research_lib.queue_repeat.off")
                    .withStyle(ChatFormatting.GRAY));
        }
        if (node.trigger()) {
            if (badges.isEmpty()) {
                headerLines.add(triggerHint(node).copy().withStyle(ChatFormatting.GRAY));
            }
        } else if (node.scienceCost().isPresent()) {
            headerLines.addAll(scienceCostLines(node, tooltipLevel));
        } else if (!node.cost().isEmpty()) {
            for (TreeSyncPacket.CostEntry cost : node.cost()) {
                headerLines.add(costLineComponent(node, cost));
            }
        }

        // §69 (F-4): the completion estimate, only on the node actually being researched (§60's
        // queue head) - it is meaningless for anything else, since no lab is working on it. Added
        // via headerLines so the tooltip's own width/height maths picks it up automatically.
        // §73: ... and the estimate belongs to the entry actually being worked on. hoveredQueueIndex
        // is -1 for a canvas/grid hover (where etaLines' own head check is the right one) and the
        // entry's queue position for a queue-card hover.
        if (hoveredQueueIndex <= 0) {
            headerLines.addAll(etaLines(node));
        }

        List<UnlockRow> unlockRows = unlockRowsOf(node); // §81: memoised per tree sync
        int shownUnlockRows = Math.min(unlockRows.size(), TOOLTIP_MAX_UNLOCK_ROWS);
        boolean hasUnlocks = !unlockRows.isEmpty();
        String revealsHeader = Component.translatable("gui.research_lib.reveals").getString();
        String overflowLine = hasUnlocks && shownUnlockRows < unlockRows.size()
                ? "+" + (unlockRows.size() - shownUnlockRows) + " more" : null;

        int contentWidth = 0;
        int contentHeight = headerLines.size() * TOOLTIP_LINE_HEIGHT;
        for (Component line : headerLines) {
            contentWidth = Math.max(contentWidth, font.width(line));
        }
        if (hasUnlocks) {
            contentWidth = Math.max(contentWidth, font.width(revealsHeader));
            contentHeight += TOOLTIP_LINE_HEIGHT;
            for (int i = 0; i < shownUnlockRows; i++) {
                contentWidth = Math.max(contentWidth, tooltipUnlockRowWidth(unlockRows.get(i)));
                contentHeight += tooltipUnlockRowHeight(unlockRows.get(i));
            }
            if (overflowLine != null) {
                contentWidth = Math.max(contentWidth, font.width(overflowLine));
                contentHeight += TOOLTIP_LINE_HEIGHT;
            }
        }

        int boxX;
        int boxY;
        if (stickyContinuation && tooltipRect != null) {
            // §40: frozen in place - a plain mouse-offset anchor can never be "caught" by the
            // cursor, so once the cursor is already inside the tooltip we simply stop moving it.
            boxX = tooltipRect[0] + TOOLTIP_PADDING;
            boxY = tooltipRect[1] + TOOLTIP_PADDING;
            // §81: ... but still re-clamped to the screen. The frozen box keeps its ORIGIN while its
            // contents can grow taller/wider between frames (an ETA line appearing, a longer unlock
            // name resolving), and the clamping above only ever ran on the fresh-anchor path - so a
            // tooltip frozen near the bottom or right edge grew straight off the screen and its last
            // rows became unreadable and unclickable.
            if (boxX + contentWidth + TOOLTIP_PADDING > width) {
                boxX = Math.max(0, width - contentWidth - TOOLTIP_PADDING);
            }
            if (boxY + contentHeight + TOOLTIP_PADDING > height) {
                boxY = Math.max(0, height - contentHeight - TOOLTIP_PADDING);
            }
        } else {
            boxX = mouseX + 12;
            boxY = mouseY - 12;
            if (boxX + contentWidth + TOOLTIP_PADDING > width) {
                boxX = mouseX - 12 - contentWidth - TOOLTIP_PADDING;
            }
            if (boxX < 0) {
                boxX = 0;
            }
            if (boxY + contentHeight + TOOLTIP_PADDING > height) {
                boxY = height - contentHeight - TOOLTIP_PADDING;
            }
            if (boxY < 0) {
                boxY = 0;
            }

            // Section 41 (2026-08-19) bug fix "ノードの詳細に確実にアイコンは表示されていません":
            // drawDetailCard's own renderItem call/draw order were verified correct in isolation (it
            // draws its icon *after* the detail panel's own background fill, same order the working
            // drawGridCell/drawTooltipUnlockRow icon calls already use) - the actual root cause is
            // this tooltip having no awareness of the fixed-position queue-cards+detail-panel overlay
            // at all. The bottom-left "List of technologies" grid (renderGridList) shares the exact
            // same X column (GRID_X == DETAIL_PANEL_X == LEFT_PANEL_MARGIN) as that overlay, sitting
            // directly below it - so clicking any node card there (a click necessarily leaves the
            // cursor hovering that same card) immediately triggers this very tooltip on the next
            // frame, and the default upward-growing anchor (mouseY - 12) very often placed the
            // tooltip box directly on top of the detail panel - icon included - silently painting
            // over it on effectively every single click. Fix: whenever the default placement would
            // intersect that fixed overlay's rectangle, flip the tooltip to grow downward from the
            // cursor instead (mirroring the existing left/right and top/bottom edge-avoidance above).
            // §73.12 (2026-09-11, user report「ツールチップの位置がおかしい」): a tooltip raised by a
            // QUEUE CARD has to stay beside that card. The §41 rule below flips the box to just
            // under the detail panel whenever the default placement would land on the fixed left
            // overlay - which is always true for a queue card, because the cards themselves live
            // inside that overlay. The result was a tooltip roughly 480px below the cursor, at the
            // bottom of the left column, describing a card at the very top of it. So for a queue
            // hover we instead push the box clear of the left column horizontally and keep it at
            // the cursor's own height; that also makes intrudesFixedOverlay false by construction,
            // which is why the §41 flip is skipped rather than fought with.
            boolean fromQueueCard = hoveredQueueIndex >= 0;
            if (fromQueueCard) {
                boxX = Math.max(boxX, LEFT_PANEL_WIDTH + TOOLTIP_PADDING + 2);
                if (boxX + contentWidth + TOOLTIP_PADDING > width) {
                    boxX = Math.max(0, width - contentWidth - TOOLTIP_PADDING);
                }
                boxY = Math.max(0, Math.min(mouseY - 12, height - contentHeight - TOOLTIP_PADDING));
            }
            boolean intrudesFixedOverlay = !fromQueueCard
                    && boxX < LEFT_PANEL_WIDTH
                    && boxY < detailPanelBottom()
                    && boxY + contentHeight + TOOLTIP_PADDING > QUEUE_CARDS_Y - 2;
            if (intrudesFixedOverlay) {
                int flipped = mouseY + 12;
                boxY = Math.min(flipped, height - contentHeight - TOOLTIP_PADDING);
                if (boxY < detailPanelBottom() + 2) {
                    boxY = detailPanelBottom() + 2;
                }
            }
        }

        int borderX0 = boxX - TOOLTIP_PADDING;
        int borderY0 = boxY - TOOLTIP_PADDING;
        int borderX1 = boxX + contentWidth + TOOLTIP_PADDING;
        int borderY1 = boxY + contentHeight + TOOLTIP_PADDING;

        // Section 59 (2026-09-08, user report "ツールチップの上にツリーのアイコンが出てきているので
        // レイヤーを調整してください"): every draw below runs inside a pose translated to
        // TOOLTIP_LAYER_Z. This tooltip is custom-drawn (Section 40) rather than going through
        // GuiGraphics#renderTooltip, so it never inherited vanilla's own tooltip depth - it was
        // drawn last in paint order but at the *same* pose depth (0) as the canvas below it. Canvas
        // node icons are drawn with GuiGraphics#renderItem, i.e. real 3D item/block models rendered
        // with depth testing, whose geometry extends toward the viewer far enough to win the depth
        // test against flat fill()/drawString() output at depth 0 - so grid icons punched through
        // the tooltip box. Vanilla solves this for its own tooltips the same way (its tooltip
        // rendering translates to z=400 before drawing), so the value here matches vanilla's.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, TOOLTIP_LAYER_Z);

        graphics.fill(borderX0, borderY0, borderX1, borderY1, TOOLTIP_BACKGROUND_COLOR);
        graphics.fill(borderX0, borderY0, borderX1, borderY0 + 1, TOOLTIP_BORDER_COLOR);
        graphics.fill(borderX0, borderY1 - 1, borderX1, borderY1, TOOLTIP_BORDER_COLOR);
        graphics.fill(borderX0, borderY0, borderX0 + 1, borderY1, TOOLTIP_BORDER_COLOR);
        graphics.fill(borderX1 - 1, borderY0, borderX1, borderY1, TOOLTIP_BORDER_COLOR);

        int lineY = boxY;
        for (Component line : headerLines) {
            graphics.drawString(font, line, boxX, lineY, 0xFFFFFF);
            lineY += TOOLTIP_LINE_HEIGHT;
        }
        if (hasUnlocks) {
            graphics.drawString(font, revealsHeader, boxX, lineY, 0xAAAAAA);
            lineY += TOOLTIP_LINE_HEIGHT;
            for (int i = 0; i < shownUnlockRows; i++) {
                lineY = drawTooltipUnlockRow(graphics, unlockRows.get(i), boxX, lineY);
            }
            if (overflowLine != null) {
                graphics.drawString(font, overflowLine, boxX, lineY, 0xFF888888);
                lineY += TOOLTIP_LINE_HEIGHT;
            }
        }

        graphics.pose().popPose();

        stickyTooltipNodeId = node.id();
        tooltipRect = new int[]{borderX0, borderY0, borderX1, borderY1};
    }

    /** §50: how tall a single {@link #renderNodeTooltip} unlock row will draw - {@link
     * #UNLOCK_ROW_RECIPE_ROW_HEIGHT} for a RECIPE row with a resolved composite icon, else the flat
     * {@link #TOOLTIP_LINE_HEIGHT} every other row uses. Consulted by {@link #renderNodeTooltip}'s
     * pre-draw height measurement pass so the box is sized correctly before any row is actually
     * drawn, and kept in lockstep with {@link #drawTooltipUnlockRow}/{@link #drawUnlockRowComposite}'s
     * own return-value stride. */
    private int tooltipUnlockRowHeight(UnlockRow row) {
        return unlockRowHeight(row);
    }

    /** Ideal on-screen width (icon offset, if any, + name text, capped at {@link
     * #TOOLTIP_UNLOCK_MAX_WIDTH}) a single {@link #renderNodeTooltip} unlock row needs - used only
     * for the tooltip box's pre-draw width measurement pass, kept in lockstep with {@link
     * #drawTooltipUnlockRow}'s own truncation width. §50: a RECIPE row with a resolved composite icon
     * reserves {@link #UNLOCK_ROW_RECIPE_ICON_SIZE} instead of {@link #UNLOCK_ROW_ICON_SIZE}. */
    private int tooltipUnlockRowWidth(UnlockRow row) {
        if (row.kind() == TreeSyncPacket.RevealKind.RECIPE && row.composite().isPresent()) {
            return Math.min(UNLOCK_ROW_RECIPE_ICON_SIZE + 3 + font.width(row.name()), TOOLTIP_UNLOCK_MAX_WIDTH);
        }
        int iconOffset = row.icon().isPresent() ? UNLOCK_ROW_ICON_SIZE + 3 : 0;
        return Math.min(iconOffset + font.width(row.name()), TOOLTIP_UNLOCK_MAX_WIDTH);
    }

    /**
     * §40: one unlock row inside the mouse-following tooltip - same shape as {@link #drawUnlockCell}
     * (the detail panel's equivalent), just drawn at the tooltip's own {@code x}/{@code lineY}
     * instead of the fixed detail-panel column, and recording its click hitbox into {@link
     * #tooltipUnlockHitboxes} instead of {@link #unlockRowHitboxes}. §50: a RECIPE-kind row whose
     * {@link UnlockRow#composite()} resolved now delegates to the same {@link
     * #drawUnlockRowComposite} the detail panel uses, for the same 3-layer composite icon; every
     * other row keeps the small-icon-then-truncated-name shape unchanged.
     */
    private int drawTooltipUnlockRow(GuiGraphics graphics, UnlockRow row, int x, int lineY) {
        if (row.kind() == TreeSyncPacket.RevealKind.RECIPE && row.composite().isPresent()) {
            int maxTextWidth = TOOLTIP_UNLOCK_MAX_WIDTH - (UNLOCK_ROW_RECIPE_ICON_SIZE + 3);
            return drawUnlockRowComposite(graphics, row, x, lineY, maxTextWidth, tooltipUnlockHitboxes);
        }
        int textX = x;
        if (row.icon().isPresent()) {
            Item item = BuiltInRegistries.ITEM.get(row.icon().get());
            graphics.pose().pushPose();
            graphics.pose().translate(x, lineY - 1, 0);
            graphics.pose().scale((float) UNLOCK_ROW_ICON_SIZE / 16f, (float) UNLOCK_ROW_ICON_SIZE / 16f, 1f);
            graphics.renderItem(new ItemStack(item), 0, 0);
            graphics.pose().popPose();
            textX = x + UNLOCK_ROW_ICON_SIZE + 3;
            // §50: a RECIPE row always takes the composite branch above when it has an icon, so this
            // branch never records a RECIPE hitbox (see resolveRecipeRow's invariant).
            // §73.17: the tooltip's ITEM/BLOCK/BREWING rows are clickable too, exactly like the
            // detail panel's - the tooltip never clips, hence the unbounded band.
            recordSimpleUnlockHitbox(row, x, lineY - 1, tooltipUnlockHitboxes, Integer.MIN_VALUE, Integer.MAX_VALUE);
        }
        graphics.drawString(font, truncate(row.name(), TOOLTIP_UNLOCK_MAX_WIDTH - (textX - x)), textX, lineY, 0xCCCCCC);
        return lineY + TOOLTIP_LINE_HEIGHT;
    }

    /**
     * §40: hit-tests {@link #tooltipUnlockHitboxes} against a click, mirroring the RECIPE-row-only
     * JEI-jump branch inside {@link #handleDetailPanelClick}. Returns {@code true} (consuming the
     * click, even when it lands inside the tooltip but not on a specific row) whenever the click is
     * anywhere within {@link #tooltipRect} - since the tooltip is drawn last (§40, top of the visual
     * stack) whatever's underneath it should not also react to the same click.
     */
    private boolean handleTooltipUnlockClick(double mouseX, double mouseY) {
        if (tooltipRect == null) {
            return false;
        }
        if (mouseX < tooltipRect[0] || mouseX >= tooltipRect[2] || mouseY < tooltipRect[1] || mouseY >= tooltipRect[3]) {
            return false;
        }
        for (UnlockRowHitbox hitbox : tooltipUnlockHitboxes) {
            if (mouseX >= hitbox.x() && mouseX < hitbox.x() + hitbox.width()
                    && mouseY >= hitbox.y() && mouseY < hitbox.y() + hitbox.height()) {
                // §73.17: per-kind dispatch (RECIPE stays §65's exact behaviour).
                openJeiForUnlockHitbox(hitbox);
                break;
            }
        }
        return true;
    }

    /**
     * Factorio-style "{@code <pack item> <seconds>sec x <times>} (<done>/<times>)" when {@code
     * cost.pack()} names a resolvable {@code research_conversion} with a plain item input (user
     * request 2026-08-16: match Factorio's science-pack cost line instead of the raw currency
     * total). Falls back to "<have> / <amount> <currency name>" - matches {@code
     * ResearchBenchScreen}'s cost line format - when {@code pack} is absent or unresolvable (older
     * data, tag-based conversion, or a currency with no single canonical pack).
     */
    private Component costLineComponent(TreeSyncPacket.NodeEntry node, TreeSyncPacket.CostEntry cost) {
        Component factorio = factorioCostLine(node, cost);
        if (factorio != null) {
            return factorio;
        }
        TreeSyncPacket.CurrencyEntry currency = ClientResearchTreeData.currency(cost.currency());
        String currencyName = currency != null ? I18n.get(currency.displayName()) : cost.currency().toString();
        long have = ClientResearchProgress.getNodeCurrency(node.id(), cost.currency());
        String text = formatAmount(have) + " / " + formatAmount(cost.amount()) + " " + currencyName;
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    /**
     * §71 (F-7): the "レベル N / M" (or "レベル N (∞)") line for a levelled node, or {@code null} for
     * an ordinary one. §72: level-explicit - a queue card names the level its own entry stands for.
     *
     * <p>§79: only the hover tooltip uses it now; the detail panel stopped printing a level line of
     * its own, because the level is already the number drawn on the node's card (§74).</p>
     */
    private Component levelLine(TreeSyncPacket.NodeEntry node, int level) {
        if (node.levels().isEmpty()) {
            return null;
        }
        var levels = node.levels().get();
        return levels.infinite()
                ? Component.translatable("gui.research_lib.level.infinite", level).withStyle(ChatFormatting.AQUA)
                : Component.translatable("gui.research_lib.level.finite", level, levels.maxLevel()).withStyle(ChatFormatting.AQUA);
    }

    /**
     * §42 (2026-08-19, replaces §41's per-pack-fixed-seconds cost line): one line per required pack
     * for a {@code science_pack_cost} node - "<pack name> <N>秒×<M>回 (<done>/<M>)" where N/M are the
     * NODE's shared {@code processing_ticks}/{@code times} (not read off the individual {@code
     * research_conversion} the way §41 did), and {@code done} is the node's shared completed-cycle
     * count ({@link ClientResearchProgress#getScienceCycles}) - identical for every pack line since
     * a cycle consumes all required packs at once. When more than one pack is required, an extra
     * trailing line makes the synchronized-consumption model explicit to the player (design doc §42:
     * "同期消費であることが伝わる表示").
     */
    private List<Component> scienceCostLines(TreeSyncPacket.NodeEntry node) {
        return scienceCostLines(node, ClientResearchProgress.currentLevel(node));
    }

    /** §72: level-explicit variant - a queue card shows the cost of the level its entry stands for,
     * and only the level actually in progress shows banked cycles against it. */
    private List<Component> scienceCostLines(TreeSyncPacket.NodeEntry node, int level) {
        List<Component> lines = new ArrayList<>();
        if (node.scienceCost().isEmpty()) {
            return lines;
        }
        TreeSyncPacket.ScienceCostEntry sc = node.scienceCost().get();
        // §71 (F-7): both numbers are the CURRENT LEVEL's, scaled by the very same ResearchLevels
        // instance the server enforces - see ClientResearchProgress#currentTimes.
        int times = ClientResearchProgress.timesAtLevel(node, level);
        String seconds = formatSeconds(ClientResearchProgress.processingTicksAtLevel(node, level)); // §81
        int done = level == ClientResearchProgress.currentLevel(node)
                ? Math.min(times, ClientResearchProgress.getScienceCycles(node)) : 0; // §74: shared work pool
        // §81 (実機レビュー「『研究済み』なのに『(0/1)』と進捗ゼロが併記されて矛盾して見える」): a
        // finished node has no progress left to report, and the banked-work counter legitimately
        // reads 0 for it (the work pool is consumed as each level completes), so the parenthesised
        // done/total is simply dropped rather than printed as a contradiction of the state line.
        boolean finished = researchFinished(node);
        for (ResourceLocation packId : sc.packs()) {
            String packName = packId.toString();
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(packId);
            if (conversion != null && conversion.item().isPresent()) {
                Item item = BuiltInRegistries.ITEM.get(conversion.item().get());
                packName = new ItemStack(item).getHoverName().getString();
            }
            // §94: 「秒×」「回」を直書きしていたので英語環境でも日本語が出ていた。翻訳キーへ。
            lines.add(costCycleLine(packName, seconds, times, finished ? -1 : done));
        }
        return lines;
    }

    /**
     * Builds the Factorio-style cost line for {@code cost}, or {@code null} when it has no {@code
     * pack}, the referenced conversion isn't synced, the conversion's input is a tag (no single item
     * to show), or its {@code amount} is non-positive (avoids a division by zero) - any of those
     * fall back to the plain currency line in {@link #costLineComponent}.
     */
    private Component factorioCostLine(TreeSyncPacket.NodeEntry node, TreeSyncPacket.CostEntry cost) {
        if (cost.pack().isEmpty()) {
            return null;
        }
        TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(cost.pack().get());
        if (conversion == null || conversion.item().isEmpty() || conversion.amount() <= 0) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(conversion.item().get());
        String packName = new ItemStack(item).getHoverName().getString();
        String seconds = formatSeconds(conversion.processingTicks()); // §81
        long times = (cost.amount() + conversion.amount() - 1) / conversion.amount();
        long have = ClientResearchProgress.getNodeCurrency(node.id(), cost.currency());
        long done = Math.min(times, have / conversion.amount());
        return costCycleLine(packName, seconds, times, researchFinished(node) ? -1 : done); // §81, §94
    }

    /**
     * §94: "{pack} {seconds}s × {times}" (+ " ({done}/{times})" unless {@code done < 0}) as a
     * translatable line, so the unit words follow the client language.
     */
    private static Component costCycleLine(String packName, String seconds, long times, long done) {
        MutableComponent line = Component.translatable("research_lib.tree.cost_cycles", packName, seconds, times);
        if (done >= 0) {
            line.append(Component.literal(" (" + done + "/" + times + ")"));
        }
        return line.withStyle(ChatFormatting.GRAY);
    }

    /**
     * §69 (F-4): the completion-estimate lines for {@code node} - "残り約◯分" (or the reason no
     * estimate is possible) plus how many labs are feeding it. Empty for every node that is not the
     * one currently being researched: the estimate is a property of the machines running <em>now</em>,
     * so attaching it to a queued-but-not-started node would be a fabricated number.
     *
     * <p>Shared by the tooltip (which is what the queue head card shows on hover) and the detail
     * panel, so the two never word the same state differently.</p>
     */
    private List<Component> etaLines(TreeSyncPacket.NodeEntry node) {
        List<Component> lines = new ArrayList<>();
        if (!node.id().equals(ClientResearchProgress.selectedNode())) {
            return lines;
        }
        Component status = ClientResearchEta.statusLine(node.id());
        if (status != null) {
            lines.add(status);
        }
        Component machines = ClientResearchEta.machineLine(node.id());
        if (machines != null) {
            lines.add(machines);
        }
        return lines;
    }

    /**
     * Bottom-left "List of technologies" (2026-08-16 second pass): every synced node (§27.2,
     * 2026-08-17 - was "the currently-active tab" before the tab bar was removed) as a scrollable,
     * JEI-style grid of icon-only cells, grouped by {@code category} then ordered by the same
     * column/row the canvas uses within each category (§27.2 note: grouping by category first keeps
     * each tree's cards together in the list even though the canvas now shows every tree's cluster
     * side by side). Returns the hovered cell's node (if any); the caller renders the shared tooltip.
     */
    private TreeSyncPacket.NodeEntry renderGridList(GuiGraphics graphics, int mouseX, int mouseY, Set<ResourceLocation> matched, List<TreeSyncPacket.NodeEntry> nodes) {
        List<TreeSyncPacket.NodeEntry> ordered = gridOrder(nodes);
        int visibleBottom = height - LEFT_PANEL_MARGIN;
        int visibleHeight = Math.max(0, visibleBottom - gridY);
        int rows = (ordered.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
        int contentHeight = rows * GRID_CELL_STRIDE;
        double maxScroll = Math.max(0, contentHeight - visibleHeight);
        gridScroll = Math.max(0, Math.min(gridScroll, maxScroll));

        graphics.fill(GRID_X - 2, gridY - 2, GRID_X + GRID_WIDTH + 2, visibleBottom + 2, 0x55000000);
        graphics.enableScissor(GRID_X, gridY, GRID_X + GRID_WIDTH, visibleBottom);

        TreeSyncPacket.NodeEntry hovered = null;
        for (int i = 0; i < ordered.size(); i++) {
            TreeSyncPacket.NodeEntry node = ordered.get(i);
            int col = i % GRID_COLUMNS;
            int row = i / GRID_COLUMNS;
            int x = GRID_START_X + col * GRID_CELL_STRIDE;
            int y = gridY + row * GRID_CELL_STRIDE - (int) gridScroll;
            if (y + GRID_CELL_SIZE < gridY || y > visibleBottom) {
                continue;
            }
            boolean dimmed = matched != null && !matched.contains(node.id());
            boolean searchHighlight = matched != null && matched.contains(node.id());
            boolean hovering = mouseX >= x && mouseX < x + GRID_CELL_SIZE
                    && mouseY >= Math.max(y, gridY) && mouseY < Math.min(y + GRID_CELL_SIZE, visibleBottom);
            drawGridCell(graphics, node, x, y, hovering, dimmed, searchHighlight);
            if (hovering) {
                hovered = node;
            }
        }

        graphics.disableScissor();
        return hovered;
    }

    /** Grid ordering (§27.2: category first, so each tree's cards stay grouped in the list even
     * though the canvas now renders every tree's cluster on one shared surface), then the same
     * column-then-row order the canvas layout uses within a category (S6.6), for a consistent feel. */
    private List<TreeSyncPacket.NodeEntry> gridOrder(List<TreeSyncPacket.NodeEntry> nodes) {
        List<TreeSyncPacket.NodeEntry> sorted = new ArrayList<>(nodes);
        Comparator<TreeSyncPacket.NodeEntry> ordering = Comparator
                .comparing((TreeSyncPacket.NodeEntry n) -> n.category().toString())
                .thenComparingInt(TreeSyncPacket.NodeEntry::column)
                .thenComparingInt(TreeSyncPacket.NodeEntry::row)
                .thenComparing(n -> n.id().toString());
        // §73 (2026-09-11, 実機検証 FAIL「対象がハイライトされるが、ソートで上に出てこない」): while a
        // query is active, relevance comes first and the ordering above becomes the tiebreak, so the
        // hits sit at the very top of the list instead of being highlighted wherever they happened
        // to fall. Non-matching nodes keep their places below (they are dimmed, not hidden, §15.4).
        // Applied here rather than in renderGridList so the click hit-testing (handleGridClick) and
        // the scroll bounds (mouseScrolled) - which both index into this same order - stay in sync.
        if (!searchRank.isEmpty()) {
            ordering = Comparator
                    .comparingInt((TreeSyncPacket.NodeEntry n) -> searchRank.getOrDefault(n.id(), RANK_NO_MATCH))
                    .thenComparing(ordering);
        }
        sorted.sort(ordering);
        return sorted;
    }

    /** §73: search relevance ranks, best first - see {@link #computeSearchMatches}/{@link #gridOrder}. */
    private static final int RANK_TITLE_PREFIX = 0;
    private static final int RANK_TITLE_CONTAINS = 1;
    private static final int RANK_TAG = 2;
    private static final int RANK_OTHER = 3;
    private static final int RANK_NO_MATCH = 4;

    /**
     * One "List of technologies" cell (also reused by {@link #renderQueueCards}, §27.1): state-
     * colored square, centered 16x16 item icon, and (for a non-trigger node with an unmet cost) a
     * small bottom-right badge showing the first currency's required amount - full name/state/cost
     * detail is tooltip-only at this size (see {@link #renderNodeTooltip}), matching the reference
     * screenshot's compact icon grid.
     */
    private void drawGridCell(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int x, int y, boolean hovering, boolean dimmed, boolean searchHighlight) {
        drawGridCell(graphics, node, x, y, hovering, dimmed, searchHighlight, ClientResearchProgress.currentLevel(node));
    }

    /** §72: level-explicit variant used by the queue strip, where one card = one queued level. */
    private void drawGridCell(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int x, int y, boolean hovering,
                              boolean dimmed, boolean searchHighlight, int level) {
        NodeState state = stateOf(node);
        List<IconGridCell.Border> borders = new ArrayList<>();
        if (hovering) {
            borders.add(new IconGridCell.Border(0xFFFFFFFF, 1));
        }
        if (node.id().equals(focusNodeId)) {
            borders.add(new IconGridCell.Border(0xFFFFD700, 2));
        }
        if (searchHighlight) {
            borders.add(new IconGridCell.Border(0xFF00E5FF, 2));
        }

        String badge = null;
        if (!node.trigger() && !node.cost().isEmpty() && state != NodeState.UNLOCKED) {
            badge = formatAmount(node.cost().get(0).amount());
        }

        // Section 39 (2026-08-17): delegates the actual cell drawing to the shared primitive reused
        // by the research node editor's card list (design doc Section 39) - this method now only
        // decides *what* to draw (background color, border set, badge text) from this screen's own
        // TreeSyncPacket-backed node/progress state, not *how* to draw a grid cell.
        // §68: the two card decorations (F-5 corner badges, F-8 retained-progress ring) ride along
        // here, so the grid cells and the queue cards - which both come through this one method -
        // and the canvas boxes above can never disagree about what a node's card looks like.
        // §81: icon stack / badge cells / pack strip from the per-sync caches, not freshly allocated.
        IconGridCell.draw(graphics, font, iconStackOf(node), x, y, GRID_CELL_SIZE, backgroundColorFor(state), borders, badge, dimmed,
                badgeCellsCached(node, level), retainedProgressRatio(node, level), progressRingColor(node),
                levelTextOf(node, level), packIcons(node)); // §74
    }

    /** Truncates {@code text} with a trailing "..." so it fits within {@code maxWidth} pixels. */
    private String truncate(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("..."))) + "...";
    }

    /**
     * §60: one laid-out card in the queue strip - its queue entry, the synced node behind it, and the
     * screen position it was drawn at. Produced once per frame by {@link #queueCardSlots()} and reused
     * by rendering, hit-testing and drag insertion-point math so the three can never disagree about
     * where a card is (the pre-§60 code re-derived the same x/y walk in both the render and the click
     * path).
     */
    private record QueueCardSlot(ResourceLocation id, TreeSyncPacket.NodeEntry node, int x, int y,
                                 /** §72: the entry's position in the authoritative queue - the only
                                  * thing that identifies a card now that the same node may occupy
                                  * several of them. Every mutation (remove, drag) travels by this. */
                                 int index,
                                 /** §72: the level this entry stands for ({@code ClientResearchProgress#queueLevelAt}). */
                                 int level) {
    }

    /** §60: how many 32px cards fit across the queue strip (4 at the current {@link #LEFT_CONTENT_WIDTH}). */
    private int queueCardCapacity() {
        return Math.max(1, (LEFT_CONTENT_WIDTH + QUEUE_CARDS_SPACING) / (QUEUE_CARD_SIZE + QUEUE_CARDS_SPACING));
    }

    /** §60: largest useful {@link #queueScroll} value for the current queue length. */
    private int maxQueueScroll() {
        return Math.max(0, ClientResearchProgress.queue().size() - queueCardCapacity());
    }

    /**
     * §60: the queue entries currently visible in the strip, left to right, starting at
     * {@link #queueScroll}. An entry whose node isn't in the current tree sync is skipped (same
     * tolerance the pre-§60 loop had), so the returned list is not necessarily a contiguous slice of
     * the queue - which is exactly why the drag code maps positions back through
     * {@code queue.indexOf(slot.id())} rather than doing index arithmetic on {@link #queueScroll}.
     */
    private List<QueueCardSlot> queueCardSlots() {
        List<ResourceLocation> queue = ClientResearchProgress.queue();
        List<QueueCardSlot> slots = new ArrayList<>();
        if (queue.isEmpty()) {
            queueScroll = 0;
            return slots;
        }
        queueScroll = Math.max(0, Math.min(queueScroll, maxQueueScroll()));
        int capacity = queueCardCapacity();
        int x = QUEUE_CARDS_X;
        for (int i = queueScroll; i < queue.size() && slots.size() < capacity; i++) {
            TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(queue.get(i));
            if (node == null) {
                continue;
            }
            slots.add(new QueueCardSlot(queue.get(i), node, x, QUEUE_CARDS_ROW_Y, i,
                    ClientResearchProgress.queueLevelAt(i)));
            x += QUEUE_CARD_SIZE + QUEUE_CARDS_SPACING;
        }
        return slots;
    }

    /**
     * §27.1 new top-of-panel section (2026-08-17): the research queue as always-visible icon cards,
     * reusing {@link #drawGridCell}'s exact look ("既存のdrawGridCell相当の見た目"). Shows a
     * "queue is empty" placeholder (never collapses to zero height) when there's nothing queued, so
     * the sections beneath it never shift.
     *
     * <p>§60 (2026-09-08) changes: (1) the <b>head card is the node being researched</b> and gets a
     * coloured outline saying so; (2) a card that cannot proceed is drawn dimmed ({@link
     * IconGridCell}'s existing {@code dimmed} overlay) - §68 (F-1) narrowed this from §60.3's "any
     * unmet prerequisite" to "unmet by something that is not in the queue either"
     * ({@link ClientResearchProgress#waitingOnQueue}), since the ordinary case of waiting behind a
     * queued prerequisite now has its own orange state instead; (3) the strip scrolls with the wheel and
     * shows a "shown/total" counter instead of the old "+N" overflow cell, because auto-queued
     * prerequisite chains are routinely longer than the four cards that fit; (4) it returns the card
     * under the cursor so {@link #render} can give queue cards the same hover tooltip canvas/grid
     * nodes get (that tooltip is where the "前提が未達です" explanation shows up).</p>
     *
     * @return the node hovered in this strip, or {@code null}
     */
    private TreeSyncPacket.NodeEntry renderQueueCards(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(QUEUE_CARDS_X - 2, QUEUE_CARDS_Y - 2, QUEUE_CARDS_X + LEFT_CONTENT_WIDTH + 2, QUEUE_CARDS_Y + QUEUE_CARDS_PANEL_HEIGHT, 0xAA000000);
        // §79 (gui-standards.md §4 #7「画面・カードの説明文 = タイトルのみ」): no「研究キュー」caption -
        // the strip of cards is self-evidently the queue. The "?" chip stays: §2 puts「初見向けの案内 =
        // ？ボタンのみ」at 適切 and the 早見表 lists it under「必ず入れる」.
        renderQueueHelpButton(graphics, mouseX, mouseY);

        List<ResourceLocation> queue = ClientResearchProgress.queue();
        if (queue.isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.research_lib.queue_empty"), QUEUE_CARDS_X + 2, QUEUE_CARDS_ROW_Y + 2, 0xFF888888);
            return null;
        }

        hoveredQueueLevel = 0;
        hoveredQueueIndex = -1; // §73: recomputed below for whichever card the cursor is on
        List<QueueCardSlot> slots = queueCardSlots();
        if (!slots.isEmpty() && queue.size() > slots.size()) {
            String counter = (queueScroll + 1) + "-" + (queueScroll + slots.size()) + "/" + queue.size();
            // §68: shifted left of the new "?" chip so the two never overlap.
            graphics.drawString(font, counter,
                    queueHelpButtonRect()[0] - 3 - font.width(counter), QUEUE_CARDS_Y + 2, 0xFF888888);
        }

        ResourceLocation activeId = ClientResearchProgress.selectedNode();
        TreeSyncPacket.NodeEntry hovered = null;
        for (QueueCardSlot slot : slots) {
            boolean hovering = !queueDragActive && mouseX >= slot.x() && mouseX < slot.x() + QUEUE_CARD_SIZE
                    && mouseY >= slot.y() && mouseY < slot.y() + QUEUE_CARD_SIZE;
            NodeState state = queueCardState(slot); // §73: per-ENTRY, not per-node
            boolean lifted = queueDragActive && slot.index() == queueDragIndex;
            // §68 (F-1) replaces §60.3's blanket "prerequisites unmet -> grey out": now that
            // "waiting for something already queued" is its own orange state, greying out is
            // reserved for a queued node that genuinely cannot proceed from the queue's contents
            // alone (a prerequisite that is neither unlocked nor queued - e.g. an un-fired trigger
            // node, which §6.10 forbids queueing). That is the only case where grey still means
            // "you must do something else first", which is what grey ought to mean.
            boolean blocked = state == NodeState.LOCKED;
            drawQueueCard(graphics, slot, state, hovering, blocked || lifted);
            // §72: the head is the entry at index 0, not "any card with the head's node id" - with
            // duplicates legal, the second card of the node being researched must not also be
            // outlined as if two labs were on it.
            if (slot.index() == 0 && slot.id().equals(activeId)) {
                // The head of the queue is what is being researched right now (§60). Green while it
                // is actually progressing; a bright amber-yellow otherwise, which stays legible over
                // the §68 dark-orange QUEUED fill (the pre-§68 0xFFFFAA00 would have muddied into it).
                IconGridCell.drawBorder(graphics, slot.x(), slot.y(), QUEUE_CARD_SIZE,
                        state == NodeState.SELECTED ? 0xFF80FF80 : 0xFFFFD24A, 1);
            }
            // §72: the repeat chip is drawn for every infinite card, hovered or not - a toggle
            // whose state is only visible on hover is a toggle nobody notices. Drawn after the cell
            // (so it sits above the F-8 progress ring that traces the same bottom-right corner) and
            // before the hover-only remove button in the opposite corner.
            if (slot.node().levels().map(l -> l.infinite()).orElse(false)) {
                renderQueueRepeatButton(graphics, slot, mouseX, mouseY);
            }
            if (hovering) {
                hovered = slot.node();
                hoveredQueueLevel = slot.level(); // §72: the tooltip describes THIS entry's level
                hoveredQueueIndex = slot.index(); // §73: ... and THIS entry's position in the queue
                // §68 (F-2): Factorio puts a red remove button on the hovered queue icon; this is
                // that button. It sits in the card's top-right corner, i.e. over the F-5 badges -
                // acceptable because it only exists while the card is hovered, and the tooltip that
                // is showing at that exact moment spells the badges out in words anyway.
                renderQueueDeleteButton(graphics, slot, mouseX, mouseY);
            }
        }

        if (queueDragActive && queueDragNodeId != null) {
            renderQueueDragOverlay(graphics, slots, mouseX, mouseY);
        }
        return hovered;
    }

    /**
     * §73 (2026-09-11): the state ONE QUEUE ENTRY is in, as opposed to the state its node is in.
     *
     * <p>{@link #stateOf} answers "what is this node doing", which is exactly right for a canvas box
     * or a grid cell - there is only ever one of those per node - but wrong for the queue strip once
     * §72 made the queue a multiset. {@code stateOf} returns {@link NodeState#SELECTED} for the node
     * at the queue's head, so all three cards of a node queued three times were painted with the
     * green "being researched" fill, which is the reported「キュー上のすべての表示がリンクしている」:
     * a node's cards all looked like the one in progress. Only the entry at index 0 is being
     * researched; every later entry of the same node is a level nobody has started, so it reads as
     * an ordinary reachable card instead.</p>
     *
     * <p>Everything else {@code stateOf} decides (UNLOCKED / LOCKED / the §68 F-1 orange QUEUED) is
     * a property of the node and is deliberately left alone, so a blocked node's cards still all
     * grey out together - that genuinely is one shared fact about the node.</p>
     */
    private NodeState queueCardState(QueueCardSlot slot) {
        NodeState state = stateOf(slot.node());
        if (state == NodeState.SELECTED && slot.index() != 0) {
            return NodeState.REACHABLE;
        }
        return state;
    }

    /**
     * §73: draws one queue card. Split out of the shared {@link #drawGridCell} path so every
     * decoration on a queue card can be resolved from the card's own entry (its index and level)
     * rather than from its node - see {@link #queueCardState} for why that distinction exists.
     */
    private void drawQueueCard(GuiGraphics graphics, QueueCardSlot slot, NodeState state, boolean hovering, boolean dimmed) {
        TreeSyncPacket.NodeEntry node = slot.node();
        List<IconGridCell.Border> borders = new ArrayList<>();
        if (hovering) {
            borders.add(new IconGridCell.Border(0xFFFFFFFF, 1));
        }
        if (node.id().equals(focusNodeId)) {
            borders.add(new IconGridCell.Border(0xFFFFD700, 2));
        }
        String badge = null;
        if (!node.trigger() && !node.cost().isEmpty() && state != NodeState.UNLOCKED) {
            badge = formatAmount(node.cost().get(0).amount());
        }
        // §81: icon stack / badge cells / pack strip from the per-sync caches, not freshly allocated.
        IconGridCell.draw(graphics, font, iconStackOf(node), slot.x(), slot.y(), QUEUE_CARD_SIZE,
                backgroundColorFor(state), borders, badge, dimmed,
                badgeCellsCached(node, slot.level()),
                retainedProgressRatio(node, slot.level()),
                queueRingColor(slot),
                levelTextOf(node, slot.level()), packIcons(node)); // §74
    }

    /**
     * §73: the progress ring colour for one queue entry. Green ("a lab is working on this right
     * now") is reserved for the head entry; a later entry of the same node that happens to carry
     * banked progress gets the cool grey-blue "retained progress" colour like any other card.
     */
    private int queueRingColor(QueueCardSlot slot) {
        return slot.index() == 0 && slot.id().equals(ClientResearchProgress.selectedNode())
                ? 0xFF80FF80 : 0xFF9FB8CC;
    }

    /** §68 (F-2): bounds of the hovered queue card's red remove button. */
    private int[] queueDeleteButtonRect(QueueCardSlot slot) {
        return new int[]{slot.x() + QUEUE_CARD_SIZE - QUEUE_DELETE_BUTTON_SIZE, slot.y(),
                QUEUE_DELETE_BUTTON_SIZE, QUEUE_DELETE_BUTTON_SIZE};
    }

    /** §68 (F-2): the red remove button itself - brighter while the cursor is actually on it, so it
     * is obvious that the button, and not the card, is what will be clicked. */
    private void renderQueueDeleteButton(GuiGraphics graphics, QueueCardSlot slot, int mouseX, int mouseY) {
        int[] rect = queueDeleteButtonRect(slot);
        boolean onButton = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], onButton ? 0xFFE04A4A : 0xFFB02828);
        String glyph = "\u00D7";
        graphics.drawString(font, glyph, rect[0] + Math.max(0, (rect[2] - font.width(glyph)) / 2), rect[1], 0xFFFFFFFF, false);
    }

    /**
     * §72: bounds of an infinite node's repeat (🔁) chip - the card's <b>bottom-right</b> corner.
     * Deliberately the opposite corner from both the §68 red remove button and the §68 F-5 badge
     * strip (top-right), so the two clickable rects on one card never overlap and the permanently
     * visible chip never hides a badge. The only thing it can overlap is the F-8 progress ring's
     * bottom-right corner pixels, which is why it is drawn after the cell.
     */
    private int[] queueRepeatButtonRect(QueueCardSlot slot) {
        return new int[]{slot.x() + QUEUE_CARD_SIZE - QUEUE_REPEAT_BUTTON_SIZE,
                slot.y() + QUEUE_CARD_SIZE - QUEUE_REPEAT_BUTTON_SIZE,
                QUEUE_REPEAT_BUTTON_SIZE, QUEUE_REPEAT_BUTTON_SIZE};
    }

    /**
     * §72: the repeat chip. Green chip + bright glyph while the toggle is on, dark chip + grey glyph
     * while it is off, brighter background while the cursor is on it (same "the button, not the
     * card, is what will be clicked" feedback the §68 remove button gives).
     *
     * <p>The glyph is hand-drawn from {@code fill} rectangles rather than a text codepoint. "🔁"
     * (U+1F501) is outside the BMP and Minecraft's font has no glyph for it at all; the BMP
     * alternatives (U+21BB and friends) come from the legacy unicode fallback font, whose glyphs are
     * a different weight from everything else on this screen and are barely legible at 7px. Two
     * opposed arrows drawn as six rectangles read as "loop" at this size and depend on no font.</p>
     */
    private void renderQueueRepeatButton(GuiGraphics graphics, QueueCardSlot slot, int mouseX, int mouseY) {
        int[] rect = queueRepeatButtonRect(slot);
        boolean on = ClientResearchProgress.isRepeat(slot.id());
        boolean onButton = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        int background = on ? (onButton ? 0xFF3E8E3E : 0xFF2A5A2A) : (onButton ? 0xFF5A5A5A : 0xFF2A2A2A);
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], background);
        drawRepeatGlyph(graphics, rect[0], rect[1], on ? 0xFFB8FFB8 : 0xFF9A9A9A);
    }

    /** §72: the two-arrow "loop" glyph inside a 9x9 chip anchored at {@code (bx, by)} - see
     * {@link #renderQueueRepeatButton} for why this is drawn rather than typeset. */
    private void drawRepeatGlyph(GuiGraphics graphics, int bx, int by, int color) {
        // upper arrow, pointing right
        graphics.fill(bx + 1, by + 2, bx + 6, by + 4, color);
        graphics.fill(bx + 6, by + 1, bx + 7, by + 5, color);
        graphics.fill(bx + 7, by + 2, bx + 8, by + 4, color);
        // lower arrow, pointing left
        graphics.fill(bx + 3, by + 5, bx + 8, by + 7, color);
        graphics.fill(bx + 2, by + 4, bx + 3, by + 8, color);
        graphics.fill(bx + 1, by + 5, bx + 2, by + 7, color);
    }

    /** §68 (F-2): bounds of the queue header's "?" chip, pinned to the strip's top-right corner. */
    private int[] queueHelpButtonRect() {
        return new int[]{QUEUE_CARDS_X + LEFT_CONTENT_WIDTH - QUEUE_HELP_BUTTON_SIZE, QUEUE_CARDS_Y + 1,
                QUEUE_HELP_BUTTON_SIZE, QUEUE_HELP_BUTTON_SIZE};
    }

    /**
     * §68 (F-2): the queue-operation cheat sheet. The three ways to queue a node (double-click,
     * Shift+left-click, the detail panel's button), the two ways to remove one and drag-to-reorder
     * are all invisible affordances; rather than spending permanent panel space on them, they live
     * behind a 9px "?" chip whose tooltip lists them. Hover state is recorded for {@link #render} to
     * draw the tooltip last, above everything else.
     */
    private void renderQueueHelpButton(GuiGraphics graphics, int mouseX, int mouseY) {
        int[] rect = queueHelpButtonRect();
        queueHelpHovered = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], queueHelpHovered ? 0xFF5A5A5A : 0xFF3A3A3A);
        graphics.drawString(font, "?", rect[0] + Math.max(0, (rect[2] - font.width("?")) / 2), rect[1] + 1,
                queueHelpHovered ? 0xFFFFFFFF : 0xFFAAAAAA, false);
    }

    /** §68 (F-2): the "?" chip's tooltip lines. */
    private List<Component> queueHelpLines() {
        return List.of(
                Component.translatable("gui.research_lib.queue_help.title"),
                Component.translatable("gui.research_lib.queue_help.add").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.queue_help.remove").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.queue_help.reorder").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.queue_help.head").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.queue_help.levels").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.queue_help.repeat").withStyle(ChatFormatting.GRAY));
    }

    /**
     * §60: the drag's visual feedback - an amber caret at the insertion point plus a copy of the
     * dragged card floating under the cursor (the card left behind in the strip is drawn dimmed by
     * {@link #renderQueueCards}). Both draw at {@link #QUEUE_DRAG_LAYER_Z} so dragging across the
     * detail panel below doesn't hide them.
     */
    private void renderQueueDragOverlay(GuiGraphics graphics, List<QueueCardSlot> slots, int mouseX, int mouseY) {
        TreeSyncPacket.NodeEntry dragged = ClientResearchTreeData.node(queueDragNodeId);
        if (dragged == null || slots.isEmpty()) {
            return;
        }
        int insertSlot = queueInsertSlotIndex(slots, mouseX);
        int caretX = insertSlot < slots.size()
                ? slots.get(insertSlot).x() - 3
                : slots.get(slots.size() - 1).x() + QUEUE_CARD_SIZE + 1;

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, QUEUE_DRAG_LAYER_Z);
        graphics.fill(caretX, QUEUE_CARDS_ROW_Y - 2, caretX + 2, QUEUE_CARDS_ROW_Y + QUEUE_CARD_SIZE + 2, 0xFFFFD700);
        drawGridCell(graphics, dragged, mouseX - QUEUE_CARD_SIZE / 2, mouseY - QUEUE_CARD_SIZE / 2, true, false, false);
        graphics.pose().popPose();
    }

    /** §60: how many of the visible cards the cursor is past the midpoint of, i.e. the strip position
     * a dropped card would take (0 .. {@code slots.size()}). */
    private int queueInsertSlotIndex(List<QueueCardSlot> slots, double mouseX) {
        int index = 0;
        for (QueueCardSlot slot : slots) {
            if (mouseX >= slot.x() + QUEUE_CARD_SIZE / 2.0) {
                index++;
            }
        }
        return index;
    }

    /**
     * §60: turns a finished drag into a {@link ReorderQueuePacket} carrying the whole intended order.
     * Deliberately does not touch {@link ClientResearchProgress} - the client never edits its own
     * queue copy; it asks, the server validates the payload is a permutation of the authoritative
     * queue, applies it and syncs back ({@code ResearchProgressStore#reorderQueue}). Dropping a card
     * back where it started sends nothing.
     */
    private void commitQueueDrag(int from, double mouseX) {
        List<ResourceLocation> queue = ClientResearchProgress.queue();
        List<QueueCardSlot> slots = queueCardSlots();
        if (from < 0 || from >= queue.size() || slots.isEmpty()) {
            return;
        }
        // §72: positions are resolved through each slot's own queue index. The pre-§72 code went
        // through queue.indexOf(id), which with duplicates legal would resolve every card of a
        // repeated node to its first entry - dragging the third card of a node would have moved the
        // first one instead.
        int insertSlot = queueInsertSlotIndex(slots, mouseX);
        int target = insertSlot < slots.size()
                ? slots.get(insertSlot).index()
                : slots.get(slots.size() - 1).index() + 1;
        List<ResourceLocation> newOrder = new ArrayList<>(queue);
        ResourceLocation draggedId = newOrder.remove(from);
        int to = Math.max(0, Math.min(target > from ? target - 1 : target, newOrder.size()));
        newOrder.add(to, draggedId);
        if (!newOrder.equals(queue)) {
            NetworkHandler.CHANNEL.sendToServer(new ReorderQueuePacket(newOrder));
        }
    }

    /** Hit-tests {@link #renderQueueCards}' cards, reusing {@link #onNodeClicked} - §29: a single
     * left-click no longer starts research (that now needs a double-click, {@link #isDoubleLeftClick})
     * exactly like the main grid ({@link #handleGridClick}); right-click still dequeues immediately,
     * unchanged. §60: a left press additionally arms a potential reorder drag (see
     * {@link #queueDragNodeId}), which only becomes a real drag once the cursor moves. */
    private boolean handleQueueCardsClick(double mouseX, double mouseY, int button) {
        if (mouseX < QUEUE_CARDS_X || mouseX >= QUEUE_CARDS_X + LEFT_CONTENT_WIDTH
                || mouseY < QUEUE_CARDS_Y || mouseY >= QUEUE_CARDS_Y + QUEUE_CARDS_PANEL_HEIGHT) {
            return false;
        }
        for (QueueCardSlot slot : queueCardSlots()) {
            if (mouseX >= slot.x() && mouseX < slot.x() + QUEUE_CARD_SIZE
                    && mouseY >= slot.y() && mouseY < slot.y() + QUEUE_CARD_SIZE) {
                // §68 (F-2): the red remove button wins over everything else on the card - checked
                // before the drag is armed, so clicking it can never be mistaken for a tiny drag,
                // and before selection, so removing a card doesn't also change the detail panel.
                int[] deleteRect = queueDeleteButtonRect(slot);
                if (button == 0
                        && mouseX >= deleteRect[0] && mouseX < deleteRect[0] + deleteRect[2]
                        && mouseY >= deleteRect[1] && mouseY < deleteRect[1] + deleteRect[3]) {
                    // §72: the entry's index goes with it, so exactly the clicked card is removed
                    // even when the same node occupies several of them.
                    NetworkHandler.CHANNEL.sendToServer(new DequeueNodePacket(slot.id(), slot.index()));
                    return true;
                }
                // §72: the repeat chip occupies the OPPOSITE (bottom-right) corner, so this test and
                // the remove-button test above can never both hit; like the remove button it is
                // resolved before the drag is armed and before selection, so toggling repeat neither
                // reads as a micro-drag nor changes what the detail panel shows.
                int[] repeatRect = queueRepeatButtonRect(slot);
                if (button == 0 && slot.node().levels().map(l -> l.infinite()).orElse(false)
                        && mouseX >= repeatRect[0] && mouseX < repeatRect[0] + repeatRect[2]
                        && mouseY >= repeatRect[1] && mouseY < repeatRect[1] + repeatRect[3]) {
                    NetworkHandler.CHANNEL.sendToServer(new ToggleRepeatPacket(slot.id()));
                    return true;
                }
                // §30: any single left click selects the node for the detail panel, independent
                // of whether it also resolves as a double-click below.
                if (button == 0) {
                    selectedNodeId = slot.id();
                    queueDragNodeId = slot.id();
                    queueDragIndex = slot.index(); // §72
                    queueDragActive = false;
                    queueDragStartX = mouseX;
                    queueDragStartY = mouseY;
                }
                // §29: right-click (dequeue) is unchanged; left-click only starts research
                // (calls onNodeClicked) on the second click of a double-click. §68 (F-2) adds no
                // Shift shortcut here: a card in the queue is already queued, so "Shift = add to
                // queue" would have nothing to mean, and a second meaning for Shift on this one
                // card kind would make the cheat sheet contradict itself.
                boolean doubleClick = button == 0 && isDoubleLeftClick(slot.id());
                if (button == 1 || doubleClick) {
                    onNodeClicked(slot.node(), button);
                }
                break;
            }
        }
        return true;
    }

    /**
     * §27.1: the detail panel is now placeholder-only when nothing is hovered/selected - the old
     * "fall back to a text queue list" behavior ({@code drawQueueList}) is gone, since
     * {@link #renderQueueCards} now owns showing the queue independently, above this panel.
     */
    private void renderDetailPanel(GuiGraphics graphics, int mouseX, int mouseY) {
        // §38: always cleared at the very top of the frame, regardless of whether a node is
        // currently selected - see the field's own Javadoc for why this must be unconditional.
        unlockRowHitboxes.clear();
        // §58: same unconditional-reset reasoning for the unlock list's scroll bookkeeping -
        // drawUnlocksSection re-derives it every frame it actually draws a list, and a frame where
        // it doesn't must leave mouseScrolled with nothing to claim.
        detailUnlockMaxScroll = 0;
        // §81: same unconditional-reset discipline for the deferred unlock-cell tooltip.
        pendingUnlockTooltip = null;
        ResourceLocation detailNodeId = currentDetailNode != null ? currentDetailNode.id() : null;
        if (!Objects.equals(detailNodeId, detailUnlockScrollNodeId)) {
            detailUnlockScrollNodeId = detailNodeId;
            detailUnlockScroll = 0;
        }
        graphics.fill(DETAIL_PANEL_X, DETAIL_PANEL_Y, DETAIL_PANEL_X + DETAIL_PANEL_WIDTH, detailPanelBottom(), 0xAA000000);

        if (currentDetailNode != null) {
            drawDetailCard(graphics, currentDetailNode, mouseX, mouseY);
            renderCreativeUnlockButton(graphics, currentDetailNode, mouseX, mouseY);
            renderCreativeRelockButton(graphics, currentDetailNode, mouseX, mouseY); // §63
        } else {
            graphics.drawString(font, Component.translatable("gui.research_lib.no_node_selected"), DETAIL_CONTENT_X, DETAIL_PANEL_Y + 4, 0xFF888888);
        }
        // §81: last, so it is above every part of the panel - see drawUnlocksSection.
        if (pendingUnlockTooltip != null) {
            graphics.renderTooltip(font, pendingUnlockTooltip, pendingUnlockTooltipX, pendingUnlockTooltipY);
        }
    }

    private void drawDetailCard(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY) {
        NodeState state = stateOf(node);
        int maxTextWidth = DETAIL_PANEL_WIDTH - 8 - DETAIL_ICON_SIZE - 4;

        Item item = BuiltInRegistries.ITEM.get(node.icon());
        graphics.renderItem(new ItemStack(item), DETAIL_CONTENT_X, DETAIL_CONTENT_Y);

        int textX = DETAIL_CONTENT_X + DETAIL_ICON_SIZE + 4;
        String title = truncate(Component.translatable(node.title()).getString(), maxTextWidth);
        graphics.drawString(font, title, textX, DETAIL_CONTENT_Y, 0xFFFFFF);
        // §61: the "前提が未達です - 研究は進みません" line is gone; the state line is plain text.
        // §68 (F-1): the amber §61 gave LOCKED now belongs to the new QUEUED state (via
        // stateTextColorFor), and LOCKED goes back to grey. That colour split is the whole point of
        // F-1 - amber has to mean "waiting its turn" and grey "blocked", or the two are as
        // indistinguishable in the detail panel as they used to be on the cards.
        graphics.drawString(font, truncate(stateLabel(state).getString(), maxTextWidth), textX, DETAIL_CONTENT_Y + 10,
                stateTextColorFor(state));

        int lineY = DETAIL_CONTENT_Y + DETAIL_ICON_SIZE + 6;
        int maxLineWidth = DETAIL_PANEL_WIDTH - 8;
        if (node.trigger()) {
            graphics.drawString(font, truncate(triggerHint(node).getString(), maxLineWidth),
                    DETAIL_CONTENT_X, lineY, 0xCCCCCC);
            lineY += 10;
        } else if (node.scienceCost().isPresent()) {
            // §79 (gui-standards.md §4 #7): neither the「Lv◯」line nor the「コスト」/「このレベルの
            // コスト」header is drawn. The level is already the number on the node's own card (§74),
            // and a line whose only content is the word "cost", directly above the cost, is the
            // 画面・カードの説明文 the standard puts at 過剰.
            List<Component> lines = scienceCostLines(node);
            int shown = Math.min(lines.size(), DETAIL_MAX_COST_ROWS);
            for (int i = 0; i < shown; i++) {
                String line = lines.get(i).getString();
                graphics.drawString(font, truncate(line, maxLineWidth), DETAIL_CONTENT_X, lineY, 0xCCCCCC);
                lineY += 10;
            }
            if (shown < lines.size()) {
                graphics.drawString(font, "+" + (lines.size() - shown) + " more", DETAIL_CONTENT_X, lineY, 0xFF888888);
                lineY += 10;
            }
        } else if (!node.cost().isEmpty()) {
            List<TreeSyncPacket.CostEntry> costs = node.cost(); // §79: no「コスト」header, see above
            int shown = Math.min(costs.size(), DETAIL_MAX_COST_ROWS);
            for (int i = 0; i < shown; i++) {
                String line = costLineComponent(node, costs.get(i)).getString();
                graphics.drawString(font, truncate(line, maxLineWidth), DETAIL_CONTENT_X, lineY, 0xCCCCCC);
                lineY += 10;
            }
            if (shown < costs.size()) {
                graphics.drawString(font, "+" + (costs.size() - shown) + " more", DETAIL_CONTENT_X, lineY, 0xFF888888);
                lineY += 10;
            }
        }

        // §69 (F-4): the completion estimate, directly under the cost block and above the unlocks
        // list, for the node being researched right now (nothing is drawn for any other node).
        // §79: the estimate only. §1「処理に時間がかかる → 進捗・残り時間を出す」is why it stays at
        // all; the「研究所◯基稼働」count under it is 詳細 and goes to the node's own hover tooltip,
        // which still prints both lines.
        List<Component> eta = etaLines(node);
        if (!eta.isEmpty()) {
            Component etaLine = eta.get(0);
            graphics.drawString(font, truncate(etaLine.getString(), maxLineWidth), DETAIL_CONTENT_X, lineY,
                    etaLine.getStyle().getColor() != null ? etaLine.getStyle().getColor().getValue() | 0xFF000000 : 0xFFCCCCCC);
            lineY += 10;
        }

        // §35 (2026-08-17, user request "コストの下に解禁されるものの一覧を表示してください"):
        // directly under the cost/trigger block above, whichever branch ran.
        // §58: the section is no longer truncated to a row cap - it is a fixed-height scroll
        // viewport running from here down to just above the tags line / action button, so however
        // many rows a node reveals, nothing below it can ever be pushed off the panel.
        // §79: the tags line is gone - tags are a search facility (§50), not something the player
        // reads off a card - so the unlock grid owns every pixel down to the action button.
        // §60: LOCKED nodes get the button too - starting one auto-queues its missing prerequisites
        // server-side (ユーザー要望「前提を自動でキューに入れ」).
        // §72: a levelled node that is already being researched keeps its button - pressing it
        // queues the next level, which is the only way to ask for one now that a finished level
        // leaves the queue instead of rolling straight into the next.
        boolean levelledInProgress = state == NodeState.SELECTED && node.levels().isPresent();
        boolean showsAction = !node.trigger() && (state == NodeState.REACHABLE || state == NodeState.LOCKED
                || state == NodeState.QUEUED || levelledInProgress);
        // §93: without a button the unlock grid may use the button's row too.
        lineY = drawUnlocksSection(graphics, node, lineY, maxLineWidth,
                showsAction ? detailActionY - 2 : detailPanelBottom() - 3, mouseX, mouseY);

        if (showsAction) {
            int[] rect = actionButtonRect();
            boolean hovering = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
            graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], hovering ? 0xFF3A78D8 : 0xFF2A5FB0);
            boolean willStart = ClientResearchProgress.selectedNode() == null;
            String label = Component.translatable(willStart ? "gui.research_lib.action.start" : "gui.research_lib.action.enqueue").getString();
            int labelX = rect[0] + Math.max(0, (rect[2] - font.width(label)) / 2);
            graphics.drawString(font, label, labelX, rect[1] + 2, 0xFFFFFF);
        }
        // §79: no「右クリックでキューから削除」hint - that is 操作の説明文, and the queue strip's own
        // "?" chip already documents every queue interaction including this one.
    }

    /**
     * §35: one resolved "thing this node unlocks" row - {@code icon} is the item id to render (empty
     * when nothing sensible resolves, e.g. an action id with no analogous item), {@code name} is the
     * already-localized display string. Produced by {@link #resolveUnlockRows}, consumed by both
     * {@link #drawUnlocksSection} (rendering) and {@link #unlockMatch} (search).
     *
     * <p>§50 (2026-08-27, user request: RECIPE rows should use the same 3-layer composite icon
     * {@code ResearchNodeEditorScreen}'s recipe-lock cards do): {@code composite} additionally
     * carries the resolved {@link CompositeRecipeIcon.Resolved} icon layers for a RECIPE-kind row -
     * {@link Optional#empty()} for every other kind, and for a RECIPE row whose id no longer resolves
     * via the client's own {@code RecipeManager} (matches {@code icon}'s own empty-when-unresolved
     * behavior, see {@link #resolveRecipeRow}). The 4-arg constructor below exists purely so the
     * three non-recipe {@code resolve*Row} methods don't need to spell out {@code Optional.empty()}
     * themselves.</p>
     */
    private record UnlockRow(TreeSyncPacket.RevealKind kind, ResourceLocation id, Optional<ResourceLocation> icon, String name, Optional<CompositeRecipeIcon.Resolved> composite, Optional<TreeSyncPacket.RevealEntry> reveal) {
        UnlockRow(TreeSyncPacket.RevealKind kind, ResourceLocation id, Optional<ResourceLocation> icon, String name, Optional<CompositeRecipeIcon.Resolved> composite) {
            this(kind, id, icon, name, composite, Optional.empty());
        }

        UnlockRow(TreeSyncPacket.RevealKind kind, ResourceLocation id, Optional<ResourceLocation> icon, String name) {
            this(kind, id, icon, name, Optional.empty());
        }
    }

    /**
     * §38 (2026-08-17): pixel rects of the currently-rendered detail panel's RECIPE-kind
     * "reveals" rows, recorded by {@link #drawUnlockCell} during every {@link #renderDetailPanel}
     * call and consulted by {@link #handleDetailPanelClick} so clicking one jumps straight to JEI's
     * recipe screen for the row's resolved output item (user request: "レシピが解禁されるものは、完成品のアイコンで解禁されるものに追加してください、またそれはクリックでJEIに飛べるようにしてください"). Cleared
     * unconditionally at the top of every {@link #renderDetailPanel} call (not just when a node
     * happens to be selected), so a stale hitbox from a previously-selected node - or from a frame
     * where nothing was selected at all - can never survive into the current frame's layout.
     */
    private final List<UnlockRowHitbox> unlockRowHitboxes = new ArrayList<>();

    /**
     * One clickable RECIPE-kind unlock row's screen rect plus what to open in JEI on click.
     *
     * <p>§65 (2026-09-08, user request "ノードから、ロックしているアイテムのレシピではなく、ロックされているレシピIDを
     * 開くようにしてください"): {@code recipeId} - the concrete recipe this node actually gates, already
     * carried by {@link UnlockRow#id()} - is now recorded alongside the result item so the click opens
     * <em>that one recipe</em> rather than every recipe producing the same output. {@code resultItemId}
     * is kept purely as the fallback focus for {@link ResearchLibJeiRuntime#openRecipe} (used when the
     * id cannot be resolved to a JEI recipe at all).</p>
     */
    private record UnlockRowHitbox(TreeSyncPacket.RevealKind kind, ResourceLocation recipeId, ResourceLocation resultItemId,
                                   Optional<TreeSyncPacket.RevealEntry> reveal, int x, int y, int width, int height) {
        /**
         * §73.17: the pre-existing RECIPE-only shape, kept so {@link #drawUnlockRowComposite} (which
         * is only ever reached for a RECIPE row, see its Javadoc) reads exactly as before.
         */
        UnlockRowHitbox(ResourceLocation recipeId, ResourceLocation resultItemId, int x, int y, int width, int height) {
            this(TreeSyncPacket.RevealKind.RECIPE, recipeId, resultItemId, Optional.empty(), x, y, width, height);
        }
    }

    /**
     * §40 (sticky hover tooltip, 2026-08-19): id of the node whose mouse-following tooltip is
     * currently frozen in place at {@link #tooltipRect}, or {@code null} when no tooltip is
     * currently shown/frozen. A plain mouse-following tooltip (anchored at a fixed offset from the
     * cursor every frame, the pre-§40 behavior) can never actually be reached by the cursor - moving
     * the mouse toward it moves it away by the exact same amount, and it vanishes the instant the
     * cursor leaves the node it's anchored to anyway. To make the tooltip's new unlock rows
     * (see {@link #renderNodeTooltip}) actually clickable, {@link #render} now also treats the
     * cursor being inside the tooltip's own last-drawn rect ({@link #tooltipRect}) as "still
     * hovering", and {@link #renderNodeTooltip} stops re-anchoring to the cursor once that sticky
     * continuation kicks in (freezing the box in place) so the cursor can glide onto it. This only
     * affects the mouse-following tooltip's own hover bookkeeping - {@code canvasHover}/
     * {@code gridHover} (§25.3's ancestor highlight, {@link #currentDetailNode} selection, etc.) are
     * computed exactly as before and never consult this field.
     */
    private ResourceLocation stickyTooltipNodeId;

    /** Screen rect ({x0,y0,x1,y1}) of the tooltip most recently drawn by {@link #renderNodeTooltip},
     * or {@code null} before the first tooltip of this screen's lifetime. See
     * {@link #stickyTooltipNodeId}. */
    private int[] tooltipRect;

    /** §40: clickable "reveals" row rects within the current mouse-following tooltip (mirrors
     * {@link #unlockRowHitboxes} for the detail panel) - cleared and repopulated every time
     * {@link #renderNodeTooltip} runs, consulted by {@link #handleTooltipUnlockClick}. */
    private final List<UnlockRowHitbox> tooltipUnlockHitboxes = new ArrayList<>();

    /**
     * §35 (2026-08-17, user requests: "コストの下に解禁されるものの一覧を表示してください" /
     * "検索の対象に解禁されるものを含めるようにしてください"): resolves every flattened {@link
     * TreeSyncPacket.RevealEntry} in {@code node.reveals()} (already display-atomic - recipe groups
     * expanded, one entry per item/block/action/brewing-match, see {@code
     * NetworkHandler#flattenReveals}) to a display row. This is the single shared resolution both
     * {@link #drawUnlocksSection} and {@link #unlockMatch} call, so the detail panel's unlock list
     * and what the search box matches against can never drift apart.
     */
    private List<UnlockRow> resolveUnlockRows(TreeSyncPacket.NodeEntry node) {
        // §89: a recipe_type lock arrives as one RECIPE_TYPE entry followed by all of its recipes (the
        // recipes are there for the JEI lock view). The list shows the machine once instead of
        // hundreds of smelting rows: recipes of a covered type are skipped here.
        java.util.Set<ResourceLocation> coveredTypes = new java.util.HashSet<>();
        for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
            if (reveal.kind() == TreeSyncPacket.RevealKind.RECIPE_TYPE) {
                coveredTypes.add(reveal.id());
            }
        }
        var level = Minecraft.getInstance().level;
        List<UnlockRow> rows = new ArrayList<>();
        for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
            if (reveal.kind() == TreeSyncPacket.RevealKind.RECIPE && !coveredTypes.isEmpty() && level != null) {
                ResourceLocation typeId = level.getRecipeManager().byKey(reveal.id())
                        .map(r -> BuiltInRegistries.RECIPE_TYPE.getKey(r.getType())).orElse(null);
                if (typeId != null && coveredTypes.contains(typeId)) {
                    continue;
                }
            }
            rows.add(switch (reveal.kind()) {
                case RECIPE -> resolveRecipeRow(reveal.id());
                case ITEM -> resolveItemRow(reveal.id());
                case BLOCK -> resolveBlockRow(reveal.id());
                case ACTION -> resolveActionRow(reveal.id());
                case BREWING -> resolveBrewingRow(reveal);
                case RECIPE_TYPE -> resolveRecipeTypeRow(reveal.id());
            });
        }
        return rows;
    }

    /** §89: "processing in <machine> (N recipes)", with the machine as icon. */
    private UnlockRow resolveRecipeTypeRow(ResourceLocation typeId) {
        String name = Component.translatable("gui.research_lib.unlock.recipe_type",
                com.yuhhamu.researchlib.client.ui.RecipeTypeMachines.name(typeId),
                com.yuhhamu.researchlib.client.ui.RecipeTypeMachines.recipeCount(typeId)).getString();
        ItemStack icon = com.yuhhamu.researchlib.client.ui.RecipeTypeMachines.icon(typeId);
        return new UnlockRow(TreeSyncPacket.RevealKind.RECIPE_TYPE, typeId,
                Optional.of(BuiltInRegistries.ITEM.getKey(icon.getItem())), name);
    }

    /**
     * {@code recipe} kind: resolves {@code recipeId} to its output {@link ItemStack} via the
     * client's own synced {@code RecipeManager} ({@link net.minecraft.world.level.Level#
     * getRecipeManager()} - available client-side too, populated by vanilla's own recipe sync on
     * login, the same source {@code RecipeBookComponent} etc. already rely on) so the row shows the
     * crafted item's display name/icon, not the raw recipe id. Falls back to the bare recipe id as
     * text (no icon) if the recipe manager doesn't know this id (shouldn't normally happen - every
     * synced {@code recipe} reveal came from a real {@code recipe_lock_group}/{@code recipes} entry
     * server-side) or its result is empty. §38: on that icon-less fallback row, {@link #drawUnlockCell}
     * simply won't register a click hitbox for it (no resolved item to open JEI on).
     *
     * <p>§50: also resolves the row's {@link CompositeRecipeIcon.Resolved} via {@link
     * CompositeRecipeIcon#resolveIcons} for the composite icon {@link #drawUnlockCell}/{@link
     * #drawTooltipUnlockRow} now draw for RECIPE rows. Note {@code reveal.id()} (this method's
     * {@code recipeId}) is already the one specific recipe actually named in the node's {@code
     * research_lib:recipe} lock/{@code recipe_lock_group} - {@code NetworkHandler#flattenReveals}
     * flattens a group into one {@code RevealEntry} per already-concrete recipe id server-side - so
     * {@code byKey(recipeId)} below always resolves the exact locked recipe directly; unlike {@code
     * ResearchNodeEditorScreen#findRecipesForResultItem}'s reverse "which recipes make this result
     * item" search (used only for the editor's own candidate-picking UI, where the author hasn't
     * chosen a specific recipe yet), there is no "which of several same-result recipes" ambiguity to
     * resolve here at all.</p>
     */
    private UnlockRow resolveRecipeRow(ResourceLocation recipeId) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            Optional<? extends Recipe<?>> recipe = level.getRecipeManager().byKey(recipeId);
            if (recipe.isPresent()) {
                CompositeRecipeIcon.Resolved composite = CompositeRecipeIcon.resolveIcons(recipe.get(), level.registryAccess());
                ItemStack result = composite.resultIcon();
                if (!result.isEmpty()) {
                    return new UnlockRow(TreeSyncPacket.RevealKind.RECIPE, recipeId, Optional.of(BuiltInRegistries.ITEM.getKey(result.getItem())), result.getHoverName().getString(), Optional.of(composite));
                }
            }
        }
        return new UnlockRow(TreeSyncPacket.RevealKind.RECIPE, recipeId, Optional.empty(), recipeId.toString());
    }

    /** {@code element} kind, item half: the item's own id/display name - trivial, {@code
     * ElementLockTarget#items()} already stores item ids directly. */
    private UnlockRow resolveItemRow(ResourceLocation itemId) {
        Item item = BuiltInRegistries.ITEM.get(itemId);
        return new UnlockRow(TreeSyncPacket.RevealKind.ITEM, itemId, Optional.of(itemId), new ItemStack(item).getHoverName().getString());
    }

    /** {@code element} kind, block half: prefers the block's own {@link Item} form (most blocks have
     * one) for both icon and name so it renders the same way every other row does; a handful of
     * blocks with no item form (e.g. fluids, fire) fall back to the block's own translation key with
     * no icon. */
    private UnlockRow resolveBlockRow(ResourceLocation blockId) {
        Block block = BuiltInRegistries.BLOCK.get(blockId);
        Item blockItem = block.asItem();
        if (blockItem != Items.AIR) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(blockItem);
            return new UnlockRow(TreeSyncPacket.RevealKind.BLOCK, blockId, Optional.of(itemId), new ItemStack(blockItem).getHoverName().getString());
        }
        return new UnlockRow(TreeSyncPacket.RevealKind.BLOCK, blockId, Optional.empty(), Component.translatable(block.getDescriptionId()).getString());
    }

    /** {@code action} kind: {@code gui.research_lib.action_name.<path>} when that translation key
     * exists (added for the five built-in Tier1 action ids, design doc §14.4), else the raw action
     * id as-is - a modpack's own Tier2 action id (§14.8) has no such key and simply shows its id. */
    private UnlockRow resolveActionRow(ResourceLocation actionId) {
        String key = "gui.research_lib.action_name." + actionId.getPath();
        String name = I18n.exists(key) ? I18n.get(key) : actionId.toString();
        // §93: a representative item instead of the 「?」 chip (hover still names the action).
        return new UnlockRow(TreeSyncPacket.RevealKind.ACTION, actionId,
                com.yuhhamu.researchlib.client.ui.ActionIcons.iconFor(actionId), name);
    }

    /** {@code research_lib:brewing} kind: centers on {@code result_potion} (the potion this
     * ingredient+base combination is expected to produce) when the node declared one, rendered as a
     * potion item (matches {@code BrewingLockTarget}'s own Javadoc: {@code result_potion} is
     * "purely display/tooltip metadata", exactly this use). Falls back to the {@code ingredient}
     * item's name (plus the base potion's name, if declared) when no {@code result_potion} was
     * given - still fully informative, just without a "finished potion" icon/name to show. */
    private UnlockRow resolveBrewingRow(TreeSyncPacket.RevealEntry reveal) {
        if (reveal.resultPotion().isPresent()) {
            Potion potion = BuiltInRegistries.POTION.get(reveal.resultPotion().get());
            ItemStack potionStack = PotionUtils.setPotion(new ItemStack(Items.POTION), potion);
            String name = potionStack.getHoverName().getString();
            // (base potion, if any, is already implied by result_potion - no separate row needed)
            // §73.17: the whole RevealEntry is kept on the row so a click can hand JEI the exact
            // (ingredient, base potion) pair this node gates - the row's own id/icon alone cannot.
            return new UnlockRow(TreeSyncPacket.RevealKind.BREWING, reveal.id(), Optional.of(BuiltInRegistries.ITEM.getKey(Items.POTION)), name, Optional.empty(), Optional.of(reveal));
        }
        Item ingredientItem = BuiltInRegistries.ITEM.get(reveal.id());
        String ingredientName = new ItemStack(ingredientItem).getHoverName().getString();
        String suffix = reveal.basePotion().map(basePotionId -> {
            Potion basePotion = BuiltInRegistries.POTION.get(basePotionId);
            String baseName = PotionUtils.setPotion(new ItemStack(Items.POTION), basePotion).getHoverName().getString();
            return " + " + baseName;
        }).orElse("");
        return new UnlockRow(TreeSyncPacket.RevealKind.BREWING, reveal.id(), Optional.of(reveal.id()), ingredientName + suffix, Optional.empty(), Optional.of(reveal));
    }

    /**
     * §35: the "what this node unlocks" section, directly under the cost/trigger block in {@link
     * #drawDetailCard} (user request: "コストの下に解禁されるものの一覧を表示してください") - same
     * header-then-rows-then-overflow shape as the cost breakdown just above it. Returns {@code
     * lineY} unchanged (and draws nothing) when {@code node} has no reveals at all, so a node with no
     * {@code locks}/{@code reveals} declared doesn't leave an empty header floating in the panel.
     */
    private int drawUnlocksSection(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int lineY, int maxLineWidth,
                                   int viewportBottom, int mouseX, int mouseY) {
        List<UnlockRow> rows = unlockRowsOf(node); // §81: memoised per tree sync
        if (rows.isEmpty()) {
            return lineY;
        }
        // §79 (gui-standards.md §4 #7): no「解禁されるもの」header - the icons under the cost block are
        // self-evidently it. Each unlock used to take a full-width row of its own (icon + localized
        // name), so a node revealing eight recipes needed eight rows and a scrollbar to show what is
        // really eight pictures; it now needs one row of eight cells, with the name on hover (名称のみ,
        // which §2 allows). The scissor-clipped scroll viewport (§58), the scroll bar and the JEI
        // click hitboxes (§38/§65/§73.17) are kept, the hitboxes now recorded per cell.
        int viewportTop = lineY;
        int viewportHeight = Math.max(0, viewportBottom - viewportTop);
        int columns = Math.max(1, (maxLineWidth + UNLOCK_CELL_SPACING) / UNLOCK_CELL_STRIDE);
        int gridRows = (rows.size() + columns - 1) / columns;
        int contentHeight = gridRows * UNLOCK_CELL_STRIDE;
        double maxScroll = Math.max(0, contentHeight - viewportHeight);
        detailUnlockMaxScroll = maxScroll;
        detailUnlockScroll = Math.max(0, Math.min(detailUnlockScroll, maxScroll));
        if (viewportHeight <= 0) {
            return viewportTop;
        }

        boolean scrollable = maxScroll > 0;
        if (scrollable) {
            columns = Math.max(1, (maxLineWidth - DETAIL_SCROLLBAR_WIDTH - 2 + UNLOCK_CELL_SPACING) / UNLOCK_CELL_STRIDE);
            gridRows = (rows.size() + columns - 1) / columns;
            contentHeight = gridRows * UNLOCK_CELL_STRIDE;
            maxScroll = Math.max(0, contentHeight - viewportHeight);
            detailUnlockMaxScroll = maxScroll;
            detailUnlockScroll = Math.max(0, Math.min(detailUnlockScroll, maxScroll));
        }
        int scrollOffset = (int) Math.round(detailUnlockScroll);

        UnlockRow hovered = null;
        graphics.enableScissor(DETAIL_PANEL_X, viewportTop, DETAIL_PANEL_X + DETAIL_PANEL_WIDTH, viewportTop + viewportHeight);
        for (int i = 0; i < rows.size(); i++) {
            int cellX = DETAIL_CONTENT_X + (i % columns) * UNLOCK_CELL_STRIDE;
            int cellY = viewportTop - scrollOffset + (i / columns) * UNLOCK_CELL_STRIDE;
            if (cellY + UNLOCK_CELL_SIZE <= viewportTop || cellY >= viewportTop + viewportHeight) {
                continue;
            }
            UnlockRow row = rows.get(i);
            drawUnlockCell(graphics, row, cellX, cellY, viewportTop, viewportTop + viewportHeight);
            if (mouseX >= cellX && mouseX < cellX + UNLOCK_CELL_SIZE
                    && mouseY >= Math.max(cellY, viewportTop)
                    && mouseY < Math.min(cellY + UNLOCK_CELL_SIZE, viewportTop + viewportHeight)) {
                hovered = row;
            }
        }
        graphics.disableScissor();

        if (scrollable) {
            int trackX = DETAIL_PANEL_X + DETAIL_PANEL_WIDTH - 2 - DETAIL_SCROLLBAR_WIDTH;
            graphics.fill(trackX, viewportTop, trackX + DETAIL_SCROLLBAR_WIDTH, viewportTop + viewportHeight, 0x33FFFFFF);
            int thumbHeight = Math.max(8, (int) ((long) viewportHeight * viewportHeight / Math.max(1, contentHeight)));
            thumbHeight = Math.min(thumbHeight, viewportHeight);
            int thumbY = viewportTop + (int) Math.round((viewportHeight - thumbHeight) * (detailUnlockScroll / maxScroll));
            graphics.fill(trackX, thumbY, trackX + DETAIL_SCROLLBAR_WIDTH, thumbY + thumbHeight, 0xAAFFFFFF);
        }
        // §81 (レビュー「解禁セルのツールチップがアクションボタンを隠す」): recorded, not drawn.
        // Drawing it here put it in the middle of drawDetailCard, so the Start/キューに追加 button -
        // drawn further down the same method, at z=0 - was painted straight over it. The tooltip is
        // flushed at the very end of renderDetailPanel instead; it is still outside the
        // enableScissor band, which is what the pre-§81 placement here was for.
        if (hovered != null) {
            pendingUnlockTooltip = Component.literal(hovered.name());
            pendingUnlockTooltipX = mouseX;
            pendingUnlockTooltipY = mouseY;
        }
        return viewportTop + viewportHeight;
    }

    /**
     * §79: one unlock as a single {@link #UNLOCK_CELL_SIZE} icon. A RECIPE row keeps the 3-layer
     * composite icon (§50), scaled to the cell, so a recipe still reads as "this machine makes this
     * thing"; every other kind draws its resolved item icon; a row that resolved no icon at all (an
     * ACTION, typically) gets a neutral placeholder chip so it still occupies a cell and can still
     * be hovered for its name, instead of silently vanishing from the list.
     */
    private void drawUnlockCell(GuiGraphics graphics, UnlockRow row, int x, int y, int clipTop, int clipBottom) {
        if (row.kind() == TreeSyncPacket.RevealKind.RECIPE && row.composite().isPresent()) {
            CompositeRecipeIcon.draw(graphics, x, y, UNLOCK_CELL_SIZE, row.composite().get());
            int hitTop = Math.max(y, clipTop);
            int hitBottom = Math.min(y + UNLOCK_CELL_SIZE, clipBottom);
            if (hitBottom > hitTop && row.icon().isPresent()) {
                unlockRowHitboxes.add(new UnlockRowHitbox(row.id(), row.icon().get(), x, hitTop, UNLOCK_CELL_SIZE, hitBottom - hitTop));
            }
            return;
        }
        if (row.icon().isPresent()) {
            graphics.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(row.icon().get())), x, y);
            recordSimpleUnlockHitbox(row, x, y, unlockRowHitboxes, clipTop, clipBottom, UNLOCK_CELL_SIZE);
            return;
        }
        graphics.fill(x, y, x + UNLOCK_CELL_SIZE, y + UNLOCK_CELL_SIZE, 0x80000000);
        graphics.drawString(font, "?", x + 5, y + 4, 0xFFAAAAAA, false);
    }

    /** §58: how tall {@link #drawUnlockCell}/{@link #drawTooltipUnlockRow} will actually draw {@code
     * row} - {@link #UNLOCK_ROW_RECIPE_ROW_HEIGHT} for a RECIPE row with a resolved composite icon,
     * else the flat 10px stride every other kind uses. The single source of truth for both the
     * detail panel's scroll-content measurement and the tooltip's pre-draw box sizing, so neither
     * can drift from what the draw methods return. */
    private int unlockRowHeight(UnlockRow row) {
        return row.kind() == TreeSyncPacket.RevealKind.RECIPE && row.composite().isPresent()
                ? UNLOCK_ROW_RECIPE_ROW_HEIGHT : TOOLTIP_LINE_HEIGHT;
    }

    /**
     * §50 (2026-08-27, user request: 汎用ユーティリティ化 - the same 3-layer composite icon
     * {@code ResearchNodeEditorScreen}'s recipe-lock cards use should also appear here and in the
     * tooltip): shared by both {@link #drawUnlockCell} (detail panel) and {@link
     * #drawTooltipUnlockRow} (mouse-following tooltip) for a RECIPE-kind row whose {@link
     * UnlockRow#composite()} resolved - draws {@link CompositeRecipeIcon#draw} at {@link
     * #UNLOCK_ROW_RECIPE_ICON_SIZE}, vertically centers the truncated name text against that taller
     * icon (unlike the small-icon rows, whose 8px icon is short enough to just line up with the text
     * baseline), and records the click hitbox as the icon's own {@code cellSize}x{@code cellSize}
     * bounding rect (task spec: "合成アイコンの外接矩形" - deliberately narrower than the old
     * full-row-width hitbox non-composite rows still use, since the composite icon itself is now the
     * obvious click target). Returns the next {@code lineY} ({@link #UNLOCK_ROW_RECIPE_ROW_HEIGHT}
     * stride).
     */
    private int drawUnlockRowComposite(GuiGraphics graphics, UnlockRow row, int x, int lineY, int maxTextWidth, List<UnlockRowHitbox> hitboxOut) {
        return drawUnlockRowComposite(graphics, row, x, lineY, maxTextWidth, hitboxOut, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /**
     * §58: {@link #drawUnlockRowComposite(GuiGraphics, UnlockRow, int, int, int, List)} with the
     * caller's visible band, for the detail panel's scrolling viewport. Only the recorded hitbox is
     * affected - the drawing itself is already cut off by the caller's {@code enableScissor} - but
     * the hitbox is plain arithmetic that the scissor cannot reach, so it is intersected with
     * {@code [clipTop, clipBottom)} here and dropped entirely when nothing of the row is visible.
     * Without this, a row scrolled above/below the viewport would still take clicks at its
     * off-screen coordinates. The tooltip passes an unbounded band (it never clips).
     */
    private int drawUnlockRowComposite(GuiGraphics graphics, UnlockRow row, int x, int lineY, int maxTextWidth,
                                       List<UnlockRowHitbox> hitboxOut, int clipTop, int clipBottom) {
        CompositeRecipeIcon.Resolved composite = row.composite().get();
        int cell = UNLOCK_ROW_RECIPE_ICON_SIZE;
        // §57: the Resolved overload, so plan A-2's "a crafting recipe's result is the main icon, so
        // don't also badge it into the bottom-right corner" rule is applied by the utility itself.
        CompositeRecipeIcon.draw(graphics, x, lineY, cell, composite);
        int textX = x + cell + 3;
        int textY = lineY + Math.max(0, (cell - font.lineHeight) / 2);
        graphics.drawString(font, truncate(row.name(), maxTextWidth), textX, textY, 0xCCCCCC);
        // §38's click-to-JEI scope: only ever reached for a RECIPE row whose composite resolved,
        // which per resolveRecipeRow's invariant always has row.icon() present too.
        int hitTop = Math.max(lineY, clipTop);
        int hitBottom = Math.min(lineY + cell, clipBottom);
        if (hitBottom > hitTop) {
            hitboxOut.add(new UnlockRowHitbox(row.id(), row.icon().get(), x, hitTop, cell, hitBottom - hitTop));
        }
        return lineY + UNLOCK_ROW_RECIPE_ROW_HEIGHT;
    }

    /**
     * §73.17 (2026-09-28, checklist 946b24f8 item 3 comment 「逆にツリー画面からJEIへ移動ができない」):
     * records the click hitbox of a <em>non</em>-composite unlock row - i.e. everything {@link
     * #drawUnlockRowComposite} does not handle. Until now only RECIPE rows with a resolved composite
     * icon were clickable, so the JEI jump was strictly one-way for every other kind: JEI's side
     * button could bring the player to the node (§38/§65/§73.15), but the node could not send them
     * back to JEI.
     *
     * <p>ACTION rows are excluded on purpose - an action id has no item, no recipe and nothing JEI
     * could possibly show - as is any row whose {@link UnlockRow#icon()} never resolved (no icon
     * drawn means nothing to click on, and nothing to focus JEI with).</p>
     *
     * <p>{@code clipTop}/{@code clipBottom} carry the caller's visible band for exactly the reason
     * {@link #drawUnlockRowComposite} documents: {@code enableScissor} cuts off the drawing but not
     * the arithmetic, so a row scrolled out of the detail panel's viewport would otherwise still
     * take clicks at its off-screen coordinates.</p>
     */
    private void recordSimpleUnlockHitbox(UnlockRow row, int x, int iconTop, List<UnlockRowHitbox> hitboxOut,
                                          int clipTop, int clipBottom) {
        recordSimpleUnlockHitbox(row, x, iconTop, hitboxOut, clipTop, clipBottom, UNLOCK_ROW_ICON_SIZE);
    }

    /** §79: the same thing for a caller that draws the icon at its own size (the detail panel's
     * {@link #UNLOCK_CELL_SIZE} grid) rather than at the tooltip's small {@link #UNLOCK_ROW_ICON_SIZE}. */
    private void recordSimpleUnlockHitbox(UnlockRow row, int x, int iconTop, List<UnlockRowHitbox> hitboxOut,
                                          int clipTop, int clipBottom, int iconSize) {
        if (row.kind() == TreeSyncPacket.RevealKind.ACTION || row.icon().isEmpty()) {
            return;
        }
        int hitTop = Math.max(iconTop, clipTop);
        int hitBottom = Math.min(iconTop + iconSize, clipBottom);
        if (hitBottom <= hitTop) {
            return;
        }
        hitboxOut.add(new UnlockRowHitbox(row.kind(), row.id(), row.icon().get(), row.reveal(),
                x, hitTop, iconSize, hitBottom - hitTop));
    }

    /**
     * §73.17: the single "this unlock row was clicked - show it in JEI" dispatch, shared by the
     * detail panel ({@link #handleDetailPanelClick}) and the mouse-following tooltip ({@link
     * #handleTooltipUnlockClick}) so the two can never drift apart again.
     *
     * <ul>
     *   <li>RECIPE - §65's behaviour verbatim: open the one gated recipe id, with the resolved
     *       result item only as the fallback focus.</li>
     *   <li>BREWING - open JEI's brewing category on the exact {@code (ingredient, base potion)}
     *       pair the node gates; {@link ResearchLibJeiRuntime#openBrewing} falls back to the result
     *       potion / the ingredient's usages when no brewing entry matches.</li>
     *   <li>ITEM/BLOCK (an {@code element} lock's two halves) - there is no recipe id to open, so
     *       this asks JEI "what makes this item", the pre-§65 {@link
     *       ResearchLibJeiRuntime#openRecipesFor} behaviour.</li>
     * </ul>
     *
     * <p>Same compileOnly + {@code ModList.isLoaded} soft-dependency guard as every other JEI call
     * site here: a no-op, never an error, when JEI is absent.</p>
     */
    private void openJeiForUnlockHitbox(UnlockRowHitbox hitbox) {
        if (!ModList.get().isLoaded("jei")) {
            return;
        }
        ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.get(hitbox.resultItemId()));
        switch (hitbox.kind()) {
            case BREWING -> hitbox.reveal().ifPresent(reveal ->
                    ResearchLibJeiRuntime.openBrewing(reveal.id(), reveal.basePotion(), reveal.resultPotion()));
            case ITEM, BLOCK -> ResearchLibJeiRuntime.openRecipesFor(icon);
            case RECIPE_TYPE -> ResearchLibJeiRuntime.openUsagesFor(icon); // §89: what the machine makes
            default -> ResearchLibJeiRuntime.openRecipe(hitbox.recipeId(), icon);
        }
    }

    /**
     * §58: whether the client player is in creative mode, i.e. whether the instant-unlock button
     * should exist at all on this client. Backed by vanilla's own client-side ability sync
     * ({@link net.minecraft.world.entity.player.Player#isCreative()} reads {@code
     * Abilities#instabuild}, which the server pushes on every gamemode change), the same way §31's
     * {@link #canUseLockStatusTool()} leans on vanilla's permission-level sync.
     *
     * <p>This is UX only, never the security boundary: {@code CreativeUnlockNodePacket}'s server-side
     * handler re-derives creative mode from the authoritative {@code ServerPlayer#gameMode} before
     * granting anything, so a client that fakes this check (or skips the GUI entirely) gains
     * nothing.</p>
     */
    private boolean canUseCreativeUnlock() {
        var player = Minecraft.getInstance().player;
        return player != null && player.isCreative();
    }

    /**
     * §58: the button is shown for any selected node that is not already unlocked - including a
     * node whose prerequisites are unmet (state {@link NodeState#LOCKED}) and a trigger node, both
     * of which the ordinary "研究開始" button deliberately refuses. That matches the unlock path
     * actually used ({@code ResearchProgressStore#adminGrant}, the same one {@code /research grant}
     * calls, which ignores cost and prerequisites by design), and is what makes the button useful
     * for its stated purpose - jumping straight to an arbitrary point in the tree while testing in
     * creative. An already-unlocked node has nothing to do, so it gets no button.
     */
    private boolean creativeUnlockAvailableFor(TreeSyncPacket.NodeEntry node) {
        return node != null && canUseCreativeUnlock() && stateOf(node) != NodeState.UNLOCKED;
    }

    /**
     * §58: bounds of the creative-only instant-unlock button, right-aligned inside the detail
     * panel's header strip ({@link #DETAIL_PANEL_Y} .. {@code + }{@link #DETAIL_HEADER_HEIGHT}).
     *
     * <p>Placement rationale: the action row at {@code detailActionY} is already fully spoken
     * for - "研究開始"/"キューに追加" occupies its whole width in the REACHABLE state and the
     * dequeue hint text occupies it in the SELECTED state - and the content above it has only ~14px
     * of slack in the §57 height budget, so neither splitting that row nor adding a second one is
     * free. The header strip, on the other hand, is genuinely empty whenever a node is selected:
     * {@link #drawDetailCard} starts drawing at {@link #DETAIL_CONTENT_Y} (= panel top + 16) and
     * only the "no node selected" placeholder ever paints into the strip, in exactly the case where
     * this button is not drawn. So the button costs zero vertical budget and cannot collide with any
     * existing element.</p>
     */
    private int[] creativeUnlockButtonRect() {
        return creativeButtonRect(Component.translatable("gui.research_lib.action.creative_unlock").getString());
    }

    /** §63: shared geometry for both creative buttons - they occupy the same header slot and are
     * mutually exclusive by construction ({@link #creativeUnlockAvailableFor} requires a node that is
     * not unlocked, {@link #creativeRelockAvailableFor} requires one that is), so they can never
     * overlap. */
    private int[] creativeButtonRect(String label) {
        int buttonWidth = Math.min(font.width(label) + 8, DETAIL_PANEL_WIDTH - 8);
        int x = DETAIL_PANEL_X + DETAIL_PANEL_WIDTH - 4 - buttonWidth;
        return new int[]{x, DETAIL_PANEL_Y + 1, buttonWidth, CREATIVE_UNLOCK_BUTTON_HEIGHT};
    }

    /**
     * §63 (2026-09-08, user request "§58の即時解禁ボタンの対になる再ロック操作"): the mirror image of
     * {@link #creativeUnlockAvailableFor} - shown only in creative, and only for a node that is
     * currently unlocked (there is nothing to take back otherwise). Like §58's button it is hidden
     * rather than greyed out outside creative, and the client-side check is UX only:
     * {@code CreativeRelockNodePacket}'s server-side {@code gameMode.isCreative()} re-check is the
     * actual authority.
     */
    private boolean creativeRelockAvailableFor(TreeSyncPacket.NodeEntry node) {
        return node != null && canUseCreativeUnlock() && stateOf(node) == NodeState.UNLOCKED;
    }

    private int[] creativeRelockButtonRect() {
        return creativeButtonRect(Component.translatable("gui.research_lib.action.creative_relock").getString());
    }

    /** §63: red-toned counterpart of {@link #renderCreativeUnlockButton} (green), so the destructive
     * direction is visually distinct from the granting one at a glance. */
    private void renderCreativeRelockButton(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY) {
        if (!creativeRelockAvailableFor(node)) {
            return;
        }
        int[] rect = creativeRelockButtonRect();
        boolean hovering = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], hovering ? 0xFFB84A4A : 0xFF8B3030);
        String label = Component.translatable("gui.research_lib.action.creative_relock").getString();
        int labelX = rect[0] + Math.max(0, (rect[2] - font.width(label)) / 2);
        graphics.drawString(font, label, labelX, rect[1] + 2, 0xFFFFFF);
        if (hovering) {
            graphics.renderTooltip(font, Component.translatable("gui.research_lib.action.creative_relock.tooltip"), mouseX, mouseY);
        }
    }

    /** §63: hit-test for the relock button, re-checking availability rather than trusting that it was
     * drawn (same discipline as {@link #handleCreativeUnlockButtonClick}). */
    private boolean handleCreativeRelockButtonClick(double mouseX, double mouseY) {
        if (!creativeRelockAvailableFor(currentDetailNode)) {
            return false;
        }
        int[] rect = creativeRelockButtonRect();
        if (mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3]) {
            NetworkHandler.CHANNEL.sendToServer(new CreativeRelockNodePacket(currentDetailNode.id()));
            return true;
        }
        return false;
    }

    /** §58: draws the instant-unlock button - skipped entirely (not greyed out) outside creative,
     * following §31's "hidden, not disabled" precedent so a survival player never sees a control
     * they cannot use. */
    private void renderCreativeUnlockButton(GuiGraphics graphics, TreeSyncPacket.NodeEntry node, int mouseX, int mouseY) {
        if (!creativeUnlockAvailableFor(node)) {
            return;
        }
        int[] rect = creativeUnlockButtonRect();
        boolean hovering = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], hovering ? 0xFF4CA45E : 0xFF2E6B3C);
        String label = Component.translatable("gui.research_lib.action.creative_unlock").getString();
        int labelX = rect[0] + Math.max(0, (rect[2] - font.width(label)) / 2);
        graphics.drawString(font, label, labelX, rect[1] + 2, 0xFFFFFF);
        if (hovering) {
            graphics.renderTooltip(font, Component.translatable("gui.research_lib.action.creative_unlock.tooltip"), mouseX, mouseY);
        }
    }

    /** §58: hit-tests {@link #creativeUnlockButtonRect()}, re-checking {@link
     * #creativeUnlockAvailableFor} rather than trusting that the button was drawn (mirrors §31's
     * {@link #handleLockStatusButtonClick}). The server-side check in {@code
     * CreativeUnlockNodePacket#handle} remains the actual authority. */
    private boolean handleCreativeUnlockButtonClick(double mouseX, double mouseY) {
        if (!creativeUnlockAvailableFor(currentDetailNode)) {
            return false;
        }
        int[] rect = creativeUnlockButtonRect();
        if (mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3]) {
            NetworkHandler.CHANNEL.sendToServer(new CreativeUnlockNodePacket(currentDetailNode.id()));
            return true;
        }
        return false;
    }

    /** Bounds of the detail panel's action button - computed once so render and click-hit-test agree. */
    private int[] actionButtonRect() {
        return new int[]{DETAIL_CONTENT_X, detailActionY, DETAIL_PANEL_WIDTH - 8, DETAIL_ACTION_HEIGHT};
    }

    /**
     * §31: whether the currently-logged-in client player may use the op-only lock-status tool.
     * Backed entirely by vanilla's own client-side permission sync ({@link
     * net.minecraft.world.entity.player.Player#hasPermissions(int)}, kept current automatically by
     * the server via entity-event permission-level pushes on login/op/deop - the same mechanism
     * vanilla itself uses to decide whether to show e.g. command-block edit UI) - no ResearchLib-
     * specific sync packet was needed for this.
     */
    private boolean canUseLockStatusTool() {
        var player = Minecraft.getInstance().player;
        return player != null && player.hasPermissions(2);
    }

    /** Bounds of the top-right lock-status button - computed once so render and click-hit-test agree. */
    private int[] lockStatusButtonRect() {
        int x = width - LOCK_STATUS_BUTTON_MARGIN - LOCK_STATUS_BUTTON_WIDTH;
        int y = LOCK_STATUS_BUTTON_MARGIN;
        return new int[]{x, y, LOCK_STATUS_BUTTON_WIDTH, LOCK_STATUS_BUTTON_HEIGHT};
    }

    /**
     * §31: draws the op-only "ロック状況確認" button - entirely skipped (not just greyed out) when
     * {@link #canUseLockStatusTool()} is false, per the user's FTB-Quests-edit-button precedent
     * ("見えなければ迷わない" - hidden, not disabled, so a non-op player never even sees a button
     * they can't use).
     */
    private void renderLockStatusButton(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!canUseLockStatusTool()) {
            return;
        }
        int[] rect = lockStatusButtonRect();
        boolean hovering = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], hovering ? 0xFFB03A3A : 0xFF802A2A);
        String label = Component.translatable("gui.research_lib.lock_status.open_button").getString();
        int labelX = rect[0] + Math.max(0, (rect[2] - font.width(label)) / 2);
        graphics.drawString(font, label, labelX, rect[1] + 3, 0xFFFFFF);
    }

    /**
     * §31: hit-tests {@link #lockStatusButtonRect()}. Re-checks {@link #canUseLockStatusTool()}
     * itself (rather than trusting that the button wasn't drawn) so a stale click can never fire the
     * request after permissions changed mid-frame; the actual authority is still the server-side
     * check in {@code RequestLockStatusPacket#handle} regardless; this is just UX, not the security
     * boundary.
     */
    private boolean handleLockStatusButtonClick(double mouseX, double mouseY) {
        if (!canUseLockStatusTool()) {
            return false;
        }
        int[] rect = lockStatusButtonRect();
        if (mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3]) {
            NetworkHandler.CHANNEL.sendToServer(new RequestLockStatusPacket());
            return true;
        }
        return false;
    }

    /**
     * The research tree editor's own op-only entry point button, stacked directly below the §31
     * lock-status button (same permission model, same "hidden not disabled" precedent). Reinstates
     * the original "ビジュアルエディター" request (design doc §26 originally, now written up
     * again after §28 replaced it with the unrelated lock-status tool - see {@code
     * ResearchNodeEditorScreen}'s class Javadoc for the full history).
     */
    private int[] editorButtonRect() {
        int x = width - LOCK_STATUS_BUTTON_MARGIN - EDITOR_BUTTON_WIDTH;
        int y = LOCK_STATUS_BUTTON_MARGIN + LOCK_STATUS_BUTTON_HEIGHT + 4;
        return new int[]{x, y, EDITOR_BUTTON_WIDTH, EDITOR_BUTTON_HEIGHT};
    }

    private void renderEditorButton(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!canUseLockStatusTool()) {
            return;
        }
        int[] rect = editorButtonRect();
        boolean hovering = mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
        int fill = edit.enabled() ? (hovering ? 0xFF4A9A5A : 0xFF3A7A4A) : (hovering ? 0xFF3A6EA5 : 0xFF2A4A72);
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], fill);
        String label = Component.translatable("gui.research_lib.edit.toggle").getString();
        int labelX = rect[0] + Math.max(0, (rect[2] - font.width(label)) / 2);
        graphics.drawString(font, label, labelX, rect[1] + 3, 0xFFFFFF);
    }

    private boolean handleEditorButtonClick(double mouseX, double mouseY) {
        if (!canUseLockStatusTool()) {
            return false;
        }
        int[] rect = editorButtonRect();
        if (mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3]) {
            // §82: the editor is a mode of this screen now, not a screen of its own.
            if (!edit.enabled()) {
                filterNodeId = null;
                filterLayout = null;
            }
            edit.toggle();
            return true;
        }
        return false;
    }

    /** @return true if the click landed anywhere inside the detail panel bounds (and was handled). */
    private boolean handleDetailPanelClick(double mouseX, double mouseY, int button) {
        if (mouseX < DETAIL_PANEL_X || mouseX >= DETAIL_PANEL_X + DETAIL_PANEL_WIDTH
                || mouseY < DETAIL_PANEL_Y || mouseY >= detailPanelBottom()) {
            return false;
        }
        if (currentDetailNode != null) {
            // §58: the creative instant-unlock button sits in the panel header, above everything
            // else this method hit-tests, so it is checked first.
            if (handleCreativeUnlockButtonClick(mouseX, mouseY)) {
                return true;
            }
            // §63: its opposite occupies the same header slot for an already-unlocked node.
            if (handleCreativeRelockButtonClick(mouseX, mouseY)) {
                return true;
            }
            NodeState state = stateOf(currentDetailNode);
            // §72: kept identical to the condition drawDetailCard renders the button under - the two
            // had drifted apart (the QUEUED state got a button that was not clickable), and the new
            // "levelled node already at the head" case must be clickable, since queueing the next
            // level is what that button now does.
            boolean levelledInProgress = state == NodeState.SELECTED && currentDetailNode.levels().isPresent();
            if (!currentDetailNode.trigger() && (state == NodeState.REACHABLE || state == NodeState.LOCKED
                    || state == NodeState.QUEUED || levelledInProgress)) { // §60/§68/§72
                int[] rect = actionButtonRect();
                if (mouseX >= rect[0] && mouseX < rect[0] + rect[2] && mouseY >= rect[1] && mouseY < rect[1] + rect[3]) {
                    onNodeClicked(currentDetailNode, 0);
                }
            }
            // §38 (user request: recipe-kind reveals should jump to JEI's recipe screen on click):
            // this is the same "compileOnly + ModList.isLoaded guard" soft-dependency pattern the
            // rest of this project's optional JEI/AE2/KubeJS integrations already use - a no-op (not
            // an error) whenever JEI isn't loaded. This class never imports any mezz.jei.* type
            // itself; ResearchLibJeiRuntime.openRecipesFor's own signature has none either, so
            // referencing it here doesn't force JEI classloading unless this branch actually runs.
            for (UnlockRowHitbox hitbox : unlockRowHitboxes) {
                if (mouseX >= hitbox.x() && mouseX < hitbox.x() + hitbox.width()
                        && mouseY >= hitbox.y() && mouseY < hitbox.y() + hitbox.height()) {
                    // §73.17: per-kind dispatch (RECIPE stays §65's exact behaviour).
                    openJeiForUnlockHitbox(hitbox);
                    break;
                }
            }
        }
        return true;
    }

    /** @return true if the click landed anywhere inside the grid list bounds (and was handled). */
    private boolean handleGridClick(double mouseX, double mouseY, int button) {
        int visibleBottom = height - LEFT_PANEL_MARGIN;
        if (mouseX < GRID_X || mouseX >= GRID_X + GRID_WIDTH || mouseY < gridY || mouseY >= visibleBottom) {
            return false;
        }
        List<TreeSyncPacket.NodeEntry> nodes = gridOrder(currentTreeNodes());
        for (int i = 0; i < nodes.size(); i++) {
            int col = i % GRID_COLUMNS;
            int row = i / GRID_COLUMNS;
            int x = GRID_START_X + col * GRID_CELL_STRIDE;
            int y = gridY + row * GRID_CELL_STRIDE - (int) gridScroll;
            if (mouseX >= x && mouseX < x + GRID_CELL_SIZE && mouseY >= y && mouseY < y + GRID_CELL_SIZE) {
                TreeSyncPacket.NodeEntry clicked = nodes.get(i);
                // §30: any single left click selects the node for the detail panel, independent of
                // whether it also resolves as a double-click below.
                if (button == 0) {
                    selectedNodeId = clicked.id();
                }
                // §29: right-click (dequeue) is unchanged; left-click only starts research (calls
                // onNodeClicked) on the second click of a double-click. The click-to-filter view
                // narrowing below (§25.4/§27) is a display feature, not "starting research", so it
                // deliberately still runs on every single left click.
                // §68 (F-2): Shift+left-click queues too, Factorio's second shortcut alongside the
                // double-click. isDoubleLeftClick is evaluated first rather than short-circuited
                // past, so a Shift-click always consumes the pending-click state and can never leave
                // a stale half of a double-click pair behind.
                boolean doubleClick = button == 0 && isDoubleLeftClick(clicked.id());
                boolean shiftQueue = button == 0 && hasShiftDown();
                // §93 (2026-12-03, 実機: 編集モードで一覧のカードを選ぶと絞り込み表示になり、その間は
                // 編集操作が効かず、キャンバスのダブルクリックが研究開始に落ちていた): in edit mode the list
                // is a way to FIND a node, so a click scrolls the canvas to it (no click-filter, which
                // blocks editing) and a double-click opens its settings instead of queueing research.
                if (edit.enabled()) {
                    if (button == 0) {
                        centerCanvasOn(clicked);
                        if (doubleClick) {
                            edit.openConfigFor(clicked.id());
                        }
                    }
                    break;
                }
                if (button == 1 || doubleClick || shiftQueue) {
                    onNodeClicked(clicked, button);
                }
                // §68: a Shift-click means "queue this", nothing more - it deliberately does not
                // also toggle the canvas filter, which would make the view jump on every shortcut.
                if (button == 0 && !shiftQueue) {
                    handleGridCardFilterClick(clicked);
                }
                break;
            }
        }
        return true;
    }

    /**
     * §25.4/§27 "案B" click-to-filter: left-clicking a "List of technologies" card, in addition to the
     * existing select/enqueue action ({@link #onNodeClicked}), filters the tree canvas down to just
     * this node's ancestor closure + itself + its direct dependents, hiding everything else. Unlike
     * the old "案A" (reuse cached full-tree coordinates, only refit the camera), this recomputes a
     * fresh, compact vertical-tree layout for just that subset via
     * {@link ResearchTreeLayout#computeSubset} (§25.6 "案B", confirmed 2026-08-17) and stores it in
     * {@link #filterLayout} - {@link #nodeScreenX}/{@link #nodeScreenY} (via {@link #rowOf}/
     * {@link #columnOf}) consult it instead of the synced coordinates whenever it's non-null. Clicking
     * the same card again toggles the filter back off (clearing {@link #filterLayout} too, reverting
     * to the cached full/cluster layout).
     */
    /** §93: pans (keeping the zoom) so {@code node} sits in the middle of the canvas. */
    private void centerCanvasOn(TreeSyncPacket.NodeEntry node) {
        double canvasCenterX = LEFT_PANEL_WIDTH + (width - LEFT_PANEL_WIDTH) / 2.0;
        panX = canvasCenterX - nodeSize() / 2.0 - rowOf(node) * SIBLING_SPACING * zoom;
        panY = height / 2.0 - nodeSize() / 2.0 - columnOf(node) * GENERATION_SPACING * zoom;
    }

    private void handleGridCardFilterClick(TreeSyncPacket.NodeEntry clicked) {
        if (clicked.id().equals(filterNodeId)) {
            filterNodeId = null;
            filterLayout = null;
            return;
        }
        // §81: the layout build (and its defences against a partial computeSubset result) moved to
        // buildFilterLayout, which the per-frame re-sync rebuild in render() shares.
        Map<ResourceLocation, ResearchTreeLayout.Position> layout = buildFilterLayout(clicked);
        if (layout == null) {
            return;
        }
        filterNodeId = clicked.id();
        filterLayout = layout;
        filterLayoutGeneration = cachedTreeGeneration;
        // §81: auto-fit only to the ids the layout actually placed, so a dropped node cannot stretch
        // the bounding box to its (meaningless) default position.
        applyFilterAutoFit(layout.keySet(), layout);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // S15.4: let the search box claim clicks within its own bounds first.
        if (searchBox != null && searchBox.isMouseOver(mouseX, mouseY)) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        // §82: an open edit-mode context menu is drawn above everything, so it gets the click first.
        if (edit.handleMenuClick(mouseX, mouseY, button)) {
            return true;
        }
        // §40: the sticky-hover tooltip is drawn last (topmost in the visual stack) and can overlap
        // the canvas/grid beneath it - so its own click handling runs before anything else.
        if (handleTooltipUnlockClick(mouseX, mouseY)) {
            return true;
        }
        if (handleLockStatusButtonClick(mouseX, mouseY)) {
            return true;
        }
        if (handleEditorButtonClick(mouseX, mouseY)) {
            return true;
        }
        if (handleQueueCardsClick(mouseX, mouseY, button)) {
            return true;
        }
        if (handleDetailPanelClick(mouseX, mouseY, button)) {
            return true;
        }
        if (handleGridClick(mouseX, mouseY, button)) {
            return true;
        }
        if (mouseX >= LEFT_PANEL_WIDTH) {
            // §82: in edit mode a node click selects/moves/opens the menu instead of starting research.
            if (edit.handleCanvasClick(mouseX, mouseY, button)) {
                return true;
            }
            int size = nodeSize();
            // §25.4: hit-test against the currently-visible (post-filter) canvas node set, not every
            // node in the tab - a node hidden by the click-filter shouldn't be clickable at its old
            // (now unoccupied) screen position.
            for (TreeSyncPacket.NodeEntry node : currentCanvasNodes) {
                int x = nodeScreenX(node);
                int y = nodeScreenY(node);
                if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size) {
                    // §30: any single left click selects the node for the detail panel, independent of
                    // whether it also resolves as a double-click below.
                    if (button == 0) {
                        selectedNodeId = node.id();
                    }
                    // §29: right-click (dequeue) is unchanged; left-click only starts research (calls
                    // onNodeClicked) on the second click of a double-click.
                    // §68 (F-2): Shift+left-click is the equivalent one-click shortcut (see
                    // handleGridClick for why the double-click test is evaluated, not short-circuited).
                    boolean doubleClick = button == 0 && isDoubleLeftClick(node.id());
                    if (button == 1 || doubleClick || (button == 0 && hasShiftDown())) {
                        onNodeClicked(node, button);
                    }
                    return true;
                }
            }
            if (button == 0) {
                dragging = true;
                dragStartX = mouseX - panX;
                dragStartY = mouseY - panY;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * §29: hand-rolled double-click detection (no OS-level equivalent is exposed through
     * {@code Screen#mouseClicked}) - returns {@code true} exactly when this left click on
     * {@code nodeId} is the second of a pair landing on the same node within
     * {@link #DOUBLE_CLICK_WINDOW_MS} of each other. Consumes the pending click state on every call
     * (whether or not it resolved as a double-click), so a third rapid click starts a fresh pair
     * rather than chaining into a second "double-click" immediately. Shared across the three node
     * representations (queue cards, grid cells, canvas nodes) - double-clicking the same node via two
     * different representations in quick succession still counts, which is harmless.
     */
    private boolean isDoubleLeftClick(ResourceLocation nodeId) {
        long now = System.currentTimeMillis();
        boolean isDouble = nodeId.equals(lastLeftClickNodeId) && (now - lastLeftClickTimeMs) <= DOUBLE_CLICK_WINDOW_MS;
        lastLeftClickNodeId = isDouble ? null : nodeId;
        lastLeftClickTimeMs = isDouble ? 0L : now;
        return isDouble;
    }

    private void onNodeClicked(TreeSyncPacket.NodeEntry node, int button) {
        NodeState state = stateOf(node);
        // §60: LOCKED is no longer refused - starting/queueing a node whose prerequisites are unmet
        // is the very case that makes the server pull those prerequisites into the queue ahead of it.
        if (state == NodeState.UNLOCKED) {
            return;
        }
        // S6.10: trigger nodes are never selectable/queueable - they unlock on their own the moment
        // the matching craft/pickup happens.
        if (node.trigger()) {
            return;
        }
        if (button == 1) {
            // §72: no index - a canvas/grid card is not a queue card, so this means "cancel the
            // highest queued level of this node" (the server removes the last occurrence).
            NetworkHandler.CHANNEL.sendToServer(new DequeueNodePacket(node.id()));
            return;
        }
        ResourceLocation head = ClientResearchProgress.selectedNode();
        if (head == null) {
            NetworkHandler.CHANNEL.sendToServer(new SelectNodePacket(node.id()));
        } else if (!head.equals(node.id()) || node.levels().isPresent()) {
            // §72: the "already the head" guard stays for an ordinary node (queueing it again has
            // nothing to mean), but a levelled node queued again is precisely how its NEXT LEVEL is
            // requested - Factorio's behaviour, and the point of this section.
            NetworkHandler.CHANNEL.sendToServer(new EnqueueNodePacket(node.id()));
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (edit.handleDrag(mouseX, mouseY, button)) {
            return true;
        }
        // §60: a press that started on a queue card becomes a reorder drag once it has moved far
        // enough - checked before the canvas pan below, which can never be armed at the same time
        // (that only arms for presses at x >= LEFT_PANEL_WIDTH, outside the queue strip entirely).
        if (queueDragNodeId != null && button == 0) {
            if (!queueDragActive
                    && (Math.abs(mouseX - queueDragStartX) > QUEUE_DRAG_THRESHOLD
                        || Math.abs(mouseY - queueDragStartY) > QUEUE_DRAG_THRESHOLD)) {
                queueDragActive = true;
            }
            return true;
        }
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
        if (edit.handleRelease(mouseX, mouseY, button)) {
            return true;
        }
        if (queueDragNodeId != null && button == 0) {
            int draggedIndex = queueDragIndex;
            boolean wasDragging = queueDragActive;
            queueDragNodeId = null;
            queueDragIndex = -1;
            queueDragActive = false;
            if (wasDragging) {
                // §60: dropping outside the queue strip cancels rather than reordering - a card
                // flung onto the tree canvas shouldn't quietly land at one end of the queue.
                if (mouseY >= QUEUE_CARDS_Y - 8 && mouseY < QUEUE_CARDS_Y + QUEUE_CARDS_PANEL_HEIGHT + 8) {
                    commitQueueDrag(draggedIndex, mouseX);
                }
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        // §60: the queue strip only fits a few cards and an auto-queued prerequisite chain can be
        // much longer, so the wheel scrolls it while the cursor is inside its own rect (disjoint from
        // the detail panel below and the canvas to the right). Claimed only when there is something
        // to scroll, so a short queue leaves the wheel to whatever is underneath.
        if (maxQueueScroll() > 0
                && mouseX >= QUEUE_CARDS_X - 2 && mouseX < QUEUE_CARDS_X + LEFT_CONTENT_WIDTH + 2
                && mouseY >= QUEUE_CARDS_Y - 2 && mouseY < QUEUE_CARDS_Y + QUEUE_CARDS_PANEL_HEIGHT) {
            queueScroll = (int) Math.max(0, Math.min(queueScroll - delta, maxQueueScroll()));
            return true;
        }
        // §58: the detail panel's "解放されるもの" list scrolls with the wheel while the cursor is
        // inside the panel's own rect. That rect (x 6..174, y 62..278 at the current constants) is
        // disjoint from both the technology grid's region below it (§81: gridY is now always below
        // the panel's own bottom by construction, see computeLeftColumnLayout) and the tree canvas'
        // x >= LEFT_PANEL_WIDTH region, so this can never steal the grid scroll or the canvas zoom.
        // The event is only claimed while there is actually something to scroll, so a short unlock
        // list leaves the wheel free.
        if (detailUnlockMaxScroll > 0
                && mouseX >= DETAIL_PANEL_X && mouseX < DETAIL_PANEL_X + DETAIL_PANEL_WIDTH
                && mouseY >= DETAIL_PANEL_Y && mouseY < detailPanelBottom()) {
            detailUnlockScroll = Math.max(0, Math.min(detailUnlockScroll - delta * DETAIL_UNLOCK_SCROLL_STEP, detailUnlockMaxScroll));
            return true;
        }
        int visibleBottom = height - LEFT_PANEL_MARGIN;
        if (mouseX >= GRID_X && mouseX < GRID_X + GRID_WIDTH && mouseY >= gridY && mouseY < visibleBottom) {
            gridScroll -= delta * GRID_CELL_STRIDE;
            int rows = (gridOrder(currentTreeNodes()).size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
            int contentHeight = rows * GRID_CELL_STRIDE;
            int visibleHeight = Math.max(0, visibleBottom - gridY);
            double maxScroll = Math.max(0, contentHeight - visibleHeight);
            gridScroll = Math.max(0, Math.min(gridScroll, maxScroll));
            return true;
        }
        if (mouseX >= LEFT_PANEL_WIDTH && mouseY >= CONTENT_TOP && delta != 0) {
            // Manual scroll-zoom (added alongside §25.4's auto-fit so the user can zoom back out/in
            // freely afterward), centered on the cursor so the world point under it stays fixed.
            double worldX = (mouseX - panX) / zoom;
            double worldY = (mouseY - panY) / zoom;
            double factor = delta > 0 ? 1.1 : 1 / 1.1;
            zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
            panX = mouseX - worldX * zoom;
            panY = mouseY - worldY * zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    /**
     * §81: HOME resets the canvas camera ({@link #resetView()}). {@code super.keyPressed} runs first,
     * so while the search box has focus HOME still means "jump to start of line" there - the EditBox
     * consumes it and this never sees it.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (edit.handleKey(keyCode)) {
            return true;
        }
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            resetView();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ §82 TreeEditHost

    @Override
    public Screen editScreen() {
        return this;
    }

    @Override
    public net.minecraft.client.gui.Font editFont() {
        return font;
    }

    @Override
    public int editScreenWidth() {
        return width;
    }

    @Override
    public int editScreenHeight() {
        return height;
    }

    @Override
    public int editCanvasLeft() {
        return LEFT_PANEL_WIDTH;
    }

    @Override
    public ResourceLocation editNodeAt(double mouseX, double mouseY) {
        if (mouseX < LEFT_PANEL_WIDTH) {
            return null;
        }
        for (TreeSyncPacket.NodeEntry node : currentCanvasNodes) {
            if (boxContains(node, (int) mouseX, (int) mouseY)) {
                return node.id();
            }
        }
        return null;
    }

    @Override
    public int[] editNodeBox(ResourceLocation id) {
        for (TreeSyncPacket.NodeEntry node : currentCanvasNodes) {
            if (node.id().equals(id)) {
                return new int[]{nodeScreenX(node), nodeScreenY(node), nodeSize()};
            }
        }
        return null;
    }

    @Override
    public int[] editSlotOf(ResourceLocation id) {
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(id);
        return node == null ? null : new int[]{node.row(), node.column()};
    }

    @Override
    public int editSlotXAt(double screenX) {
        return (int) Math.round((screenX - panX) / (SIBLING_SPACING * zoom));
    }

    @Override
    public int editSlotYAt(double screenY) {
        return (int) Math.round((screenY - panY) / (GENERATION_SPACING * zoom));
    }

    @Override
    public int[] editSlotToScreen(int slotX, int slotY) {
        return new int[]{
                (int) Math.round(panX + slotX * SIBLING_SPACING * zoom),
                (int) Math.round(panY + slotY * GENERATION_SPACING * zoom)};
    }

    @Override
    public boolean editSlotOccupied(int slotX, int slotY, ResourceLocation ignore) {
        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            if (!node.id().equals(ignore) && node.row() == slotX && node.column() == slotY) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ResourceLocation editSelected() {
        return selectedNodeId;
    }

    @Override
    public void editSelect(ResourceLocation id) {
        selectedNodeId = id;
    }

    @Override
    public boolean editBlocked() {
        return filterLayout != null;
    }

    /**
     * §68 (F-1): {@link #QUEUED} splits the pre-§68 single "locked" lump in two, matching Factorio's
     * three-valued technology colouring (green = researchable now, orange = becomes researchable once
     * the queue drains, grey = blocked by something you have not queued).
     */
    private enum NodeState {
        LOCKED, QUEUED, REACHABLE, SELECTED, UNLOCKED
    }
}
