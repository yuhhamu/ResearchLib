package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.block.ResearchLabMenu;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
import com.yuhhamu.researchlib.client.gui.MachineGuiContext;
import com.yuhhamu.researchlib.client.gui.MachineGuiHooks;
import com.yuhhamu.researchlib.core.gui.GuiLayout;
import net.minecraftforge.registries.ForgeRegistries;
import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.client.ui.IconGridCell;
import com.yuhhamu.researchlib.core.data.ResearchLevels;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import com.yuhhamu.researchlib.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * §74.2 (2026-09-28, ユーザー要望「研究台と研究所のGUIを完全に作り直してください、画像はFactorioの実際の
 * 研究所のGUIです」): the research lab GUI, rebuilt around the reference screenshot the user supplied.
 *
 * <h3>Layout, top to bottom</h3>
 * <ol>
 *   <li><b>Science pack slots.</b> One slot per accepted {@code research_conversion}, straight under
 *       the title, wrapping every 9. A pack added by another mod simply lengthens the row - the
 *       whole band is laid out from {@code ResearchLabMenu#inputRows()} rather than a constant.
 *       Under every slot holding a <em>required</em> pack sits a thin bar showing how far into the
 *       current cycle the research is - Factorio's partially-consumed-pack indicator.</li>
 *   <li><b>The info band.</b> On the left, three stacked bars; on the right, the card of whatever is
 *       being researched (the very same {@link IconGridCell} the tree screen draws, so the level
 *       number, the ∞ marker and the §74 pack strip all come along for free). Clicking the card
 *       opens the research tree focused on that node.</li>
 *   <li><b>Modules, fuel, the FE gauge.</b></li>
 *   <li><b>The player inventory.</b></li>
 * </ol>
 *
 * <h3>The three bars, and why they can exist at all</h3>
 * <ul>
 *   <li><b>Green - the whole research.</b> {@code work / total} straight out of the scope's shared
 *       pool (§74). Before the shared pool there was no such number on a lab at all: each lab only
 *       knew its own private cycle timer, which is exactly the "各研究所が進行度を完全に共有できて
 *       いません" this whole change set exists to fix. Ten labs now show one identical bar.</li>
 *   <li><b>Blue - the current cycle.</b> {@code work mod unit}, also shared, which is what makes the
 *       little bars under the pack slots agree across machines.</li>
 *   <li><b>Magenta - productivity.</b> §74.1, after the user's note that the magenta bar in the
 *       reference shot is the productivity module's. It fills with the bonus work productivity
 *       modules bank and, on reaching one full cycle, that cycle is credited free of science packs.
 *       Drawn only when something in the scope actually has a productivity module.</li>
 * </ul>
 *
 * <p>Still no bespoke texture (§43/§46's standing constraint): the panel is a hand-drawn vanilla
 * bevel and each slot is the 18x18 cell cut out of {@code generic_54.png}.</p>
 */
public class ResearchLabScreen extends AbstractContainerScreen<ResearchLabMenu> {

    private static final ResourceLocation CONTAINER_BACKGROUND = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final int SLOT_BG_U = 7;
    private static final int SLOT_BG_V = 17;
    private static final int SLOT_SIZE = 18;

    /** §74.2: edge of the "currently researching" card in the info band - the tree screen's own
     * grid-cell size, so the two are literally the same picture. */
    private static final int CARD_SIZE = IconGridCell.SIZE;

    private static final int COLOR_BAR_BG = 0xFF1E1E1E;
    private static final int COLOR_RESEARCH = 0xFF3FBF3F;
    private static final int COLOR_PRODUCTIVITY = 0xFFC050D0;

    /** §81 (gui-standards.md §2「色・装飾 = 2「状態色のみ」」): the FE gauge's three states.
     * Red used to be the gauge's ONLY colour, so a lab sitting on a full buffer (実機 {@code srv caps}
     * で stored:10000 / max:10000) looked like it was in trouble - the exact opposite of what red
     * means everywhere else in this GUI (a missing pack's outline, the bench's multi-pack band). */
    private static final int COLOR_ENERGY_HIGH = COLOR_RESEARCH;
    private static final int COLOR_ENERGY_MID = 0xFFFFD24A;
    private static final int COLOR_ENERGY_LOW = 0xFFE04030;

    /** §81 (gui-standards.md §2「初見向けの案内 = 2「？ボタンのみ」」, 早見表「必ず入れる」):
     * size of the help chip. The tree screen has had one since §68; the two machines did not, which
     * the standard reads as 不足 rather than as restraint. */
    private static final int HELP_CHIP_SIZE = 9;

    private int energyBarX;
    private int energyBarY;
    private int energyBarWidth;
    private int energyBarHeight;
    private int cardX;
    private int cardY;
    private boolean helpChipHovered;

    /** §81 (レビュー「毎フレームのアロケーション」): per-selected-node cache for the three
     * things this screen used to recompute on every single frame - {@code requiredPackItems} (a
     * HashSet plus one conversion lookup per pack), {@code packIcons} (an ArrayList plus an ItemStack
     * per pack) and the card's own ItemStack. All three depend on nothing but the node, so they are
     * rebuilt when the node changes and not 60 times a second while it does not. */
    private ResourceLocation nodeCacheId;
    private boolean nodeCacheValid;
    /** §81: {@link ClientResearchTreeData#generation()} the cache was built from, so a datapack
     * reload or resync while the GUI is open rebuilds it instead of serving the old tree's packs. */
    private int nodeCacheGeneration = -1;
    private Set<Item> nodeCacheRequired = Set.of();
    private List<ItemStack> nodeCacheIcons = List.of();
    private ItemStack nodeCacheCardIcon = ItemStack.EMPTY;

    /** §81: {@link #acceptedItemOf}'s answer per input slot. It is a {@code conversionOrder} lookup
     * plus a map lookup per slot per frame otherwise, and the layout it reads never changes while
     * the menu is open. Rebuilt until every entry resolves, since the conversions may still be
     * arriving when the GUI first opens. */
    private Item[] acceptedItems;
    private Item[] genericItems = new Item[0];
    private boolean acceptedItemsComplete;
    private int acceptedItemsGeneration = -1;
    private final MachineGuiContext ctx;

    public ResearchLabScreen(ResearchLabMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(menu.blockEntity().getBlockState().getBlock());
        this.ctx = new MachineGuiContext(blockId == null ? new ResourceLocation("research_lib", "research_lab") : blockId,
                "lab", menu.layout());
        this.imageWidth = menu.imageWidth();
        // §74.2: the menu owns the layout arithmetic now, so the screen cannot drift from where the
        // slots actually are (§46 kept a second copy of it here and the two had to be hand-synced).
        this.imageHeight = menu.imageHeight();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        // §81: the whole frame's node-derived data, resolved once here instead of per draw call.
        refreshNodeCache(selectedNodeEntry());
        refreshAcceptedItems();
        fillContext(graphics, mouseX, mouseY, partialTick);
        ctx.phase = "background";
        MachineGuiHooks.get().draw(ctx);

        if (ctx.drawn("panel")) {
            drawPanel(graphics, x, y);
        }
        if (ctx.drawn("slot_backgrounds")) {
            renderSlotBackgrounds(graphics, x, y);
        }
        renderPackSlotDecorations(graphics, x, y);
        if (ctx.drawn("tool_ghosts")) {
            renderToolSlotGhosts(graphics, x, y);
        }
        renderInfoBand(graphics, x, y);
        if (ctx.drawn("energy_bar")) {
            renderEnergyBar(graphics, x, y);
        }
        if (ctx.drawn("fuel_bar")) {
            renderFuelProgress(graphics, x, y);
        }
    }

    private void fillContext(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ctx.beginFrame(graphics, leftPos, topPos, imageWidth, imageHeight, mouseX, mouseY, partialTick);
        TreeSyncPacket.NodeEntry node = selectedNodeEntry();
        ctx.node = node == null ? null : node.id();
        ctx.nodeTitle = node == null ? null : Component.translatable(node.title());
        ctx.level = node == null ? 0 : ClientResearchProgress.currentLevel(node);
        long totalWork = node == null || node.scienceCost().isEmpty() ? 0 : ClientResearchProgress.totalWork(node);
        ctx.progress = totalWork <= 0 ? 0 : Math.min(1.0, ClientResearchProgress.smoothScienceWork(node) / (double) totalWork);
        ctx.cycle = menu.blockEntity().cyclePermille() / 1000.0;
        ctx.productivity = menu.blockEntity().productivityPermille() / 1000.0;
        ctx.hasProductivity = menu.blockEntity().hasProductivity();
        ctx.energy = menu.blockEntity().clientEnergyStored();
        ctx.energyCapacity = menu.blockEntity().clientEnergyCapacity();
        int total = Math.max(1, menu.blockEntity().fuelBurnTicksTotal());
        ctx.fuel = Math.min(1.0, menu.blockEntity().fuelBurnTicksRemaining() / (double) total);
        var state = menu.blockEntity().getBlockState();
        ctx.active = state.hasProperty(ResearchLabBlock.ACTIVE) && state.getValue(ResearchLabBlock.ACTIVE);
    }

    private void drawPanel(GuiGraphics graphics, int x, int y) {
        GuiLayout layout = menu.layout();
        if (layout.background() != null) {
            graphics.blit(layout.background(), x, y, 0, 0, imageWidth, imageHeight, layout.textureWidth(), layout.textureHeight());
            return;
        }
        drawBevelPanel(graphics, x, y, x + imageWidth, y + imageHeight);
    }

    /** §81: see {@link #nodeCacheId}. */
    private void refreshNodeCache(TreeSyncPacket.NodeEntry node) {
        ResourceLocation id = node == null ? null : node.id();
        int generation = ClientResearchTreeData.generation();
        if (nodeCacheValid && generation == nodeCacheGeneration && Objects.equals(id, nodeCacheId)) {
            return;
        }
        nodeCacheId = id;
        nodeCacheGeneration = generation;
        nodeCacheValid = true;
        nodeCacheRequired = requiredPackItems(node);
        nodeCacheIcons = packIcons(node);
        nodeCacheCardIcon = node == null
                ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(node.icon()));
    }

    /** §81: see {@link #acceptedItems}. */
    private void refreshAcceptedItems() {
        int generation = ClientResearchTreeData.generation();
        if (acceptedItemsComplete && generation == acceptedItemsGeneration) {
            return;
        }
        acceptedItemsGeneration = generation;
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
                complete = false; // not synced yet - try again next frame
                continue;
            }
            items[i] = conversion.item().isEmpty() ? null : BuiltInRegistries.ITEM.get(conversion.item().get());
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
        genericItems = generic.toArray(new Item[0]);
        acceptedItems = items;
        acceptedItemsComplete = complete;
    }

    /** Vanilla-style pseudo-bevel panel (light fill, light top/left, dark bottom/right). */
    private void drawBevelPanel(GuiGraphics graphics, int x1, int y1, int x2, int y2) {
        graphics.fill(x1, y1, x2, y2, ctx.color("panel", 0xFFC6C6C6));
        graphics.fill(x1, y1, x2, y1 + 1, 0xFFFFFFFF);
        graphics.fill(x1, y1, x1 + 1, y2, 0xFFFFFFFF);
        graphics.fill(x1, y2 - 1, x2, y2, 0xFF555555);
        graphics.fill(x2 - 1, y1, x2, y2, 0xFF555555);
    }

    /** §46: a vanilla empty-slot cell under every real slot, instead of one whole-grid blit. */
    private void renderSlotBackgrounds(GuiGraphics graphics, int x, int y) {
        for (var slot : menu.slots) {
            graphics.blit(CONTAINER_BACKGROUND, x + slot.x - 1, y + slot.y - 1, SLOT_BG_U, SLOT_BG_V, SLOT_SIZE, SLOT_SIZE);
        }
    }

    /**
     * §74.2: the science-pack row's own decorations - the part of the reference screenshot that
     * makes a Factorio lab readable at a glance.
     *
     * <ul>
     *   <li>A pack this research does not want is dimmed, so the eye goes straight to the ones that
     *       matter however many slots the modpack has produced.</li>
     *   <li>A required pack that is present gets a green outline; one that is missing gets a red
     *       one. §43's separate "chip row" said the same thing in a second place and could disagree
     *       with the slots; there is only one place now.</li>
     *   <li>Under every required slot, a thin bar showing the shared cycle progress - the
     *       partially-consumed-pack indicator. It is the <em>shared</em> fraction (§74), so two labs
     *       show the same fill rather than two private timers.</li>
     * </ul>
     */
    private void renderPackSlotDecorations(GuiGraphics graphics, int x, int y) {
        Set<Item> requiredItems = nodeCacheRequired; // §81: cached, see #refreshNodeCache

        for (int i = 0; i < menu.inputSlotCount(); i++) {
            var slot = menu.slots.get(i);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            boolean generic = menu.blockEntity().packSlots().isGeneric(i);
            Item accepted = generic ? cyclingGenericItem() : acceptedItemOf(i);
            // §83 (要望「対応するサイエンスパックのシルエットを表示する」): every empty pack slot shows a
            // faded ghost of its own pack, not only the ones the current research needs - each slot
            // belongs to exactly one pack, so the row reads as a labelled set at a glance. §75 drew
            // it for required slots only.
            if (ctx.drawn("pack_ghosts")) {
                drawSlotGhost(graphics, x, y, slot, accepted);
            }
            if (!ctx.drawn("pack_outlines")) {
                continue;
            }
            if (generic) {
                if (!slot.getItem().isEmpty() && requiredItems.contains(slot.getItem().getItem())) {
                    drawSlotOutline(graphics, sx, sy, 0xFF55CC55);
                }
                continue;
            }
            boolean required = accepted != null && requiredItems.contains(accepted);
            if (!required) {
                // §81: the dim veil itself is drawn by #renderNonRequiredDimming, after the slot
                // items - see there. Nothing else about a non-required slot is decorated.
                continue;
            }
            boolean present = !slot.getItem().isEmpty();
            drawSlotOutline(graphics, sx, sy, present ? 0xFF55CC55 : 0xFFCC5555);
            // §84: the per-slot cycle bar that used to sit under each required slot is gone - the
            // pack being worn down now carries its own durability bar (PackWearDecorator), on the
            // item itself, exactly where Factorio shows it.
        }
    }

    /**
     * §81 (2026-10-31, 実機「非必須パックスロットの減光がアイテムに効かず、アイテムだけ原色で
     * 残って描画バグに見える」): the "this research does not want this pack" veil.
     *
     * <p>It used to be drawn from {@code renderBg}, which runs <em>before</em>
     * {@code AbstractContainerScreen} paints the slots - and the slot items go up at z=150. So the
     * cell went grey and the pack sitting in it stayed fully lit, which reads as a rendering fault
     * rather than as "not needed". Drawn here instead: after {@code super.render}, lifted to z=400,
     * the same treatment §76 gave the bench's timing bar for exactly this reason.</p>
     */
    private Item cyclingGenericItem() {
        if (genericItems.length == 0) {
            return null;
        }
        long t = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() / 20L : 0L;
        return genericItems[(int) (t % genericItems.length)];
    }

    private void renderNonRequiredDimming(GuiGraphics graphics) {
        if (!ctx.drawn("pack_dimming")) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        for (int i = 0; i < menu.inputSlotCount(); i++) {
            var slot = menu.slots.get(i);
            int sx = leftPos + slot.x - 1;
            int sy = topPos + slot.y - 1;
            if (!menu.blockEntity().isInputSlotAllowed(i)) {
                // §83: a pack above this lab's tier - the slot exists so the set is complete, but it
                // refuses the pack. Darker than "not needed", plus a padlock.
                graphics.fill(sx, sy, sx + SLOT_SIZE, sy + SLOT_SIZE, 0xA0000000);
                drawPadlock(graphics, sx + SLOT_SIZE - 8, sy + 2);
                continue;
            }
            if (!slot.getItem().isEmpty()) {
                // §85 (ユーザー要望「研究所内にサイエンスパックが配置されているとき、研究していなくても
                // grayアウトさせないようにしてください」): a slot holding packs is never veiled - the
                // pack is shown as it is. Only empty slots carry the "not needed" dimming.
                continue;
            }
            if (menu.blockEntity().packSlots().isGeneric(i)) {
                if (!nodeCacheRequired.isEmpty()) {
                    continue;
                }
            } else {
                Item accepted = acceptedItemOf(i);
                if (accepted != null && nodeCacheRequired.contains(accepted)) {
                    continue;
                }
            }
            graphics.fill(sx, sy, sx + SLOT_SIZE, sy + SLOT_SIZE, 0x60000000);
        }
        graphics.pose().popPose();
    }

    /** §83: a 7x8 pixel padlock (shackle over a gold body) marking a slot this lab tier refuses. */
    private static void drawPadlock(GuiGraphics graphics, int px, int py) {
        int shackle = 0xFFB0B0B0;
        int body = 0xFFE0B040;
        int bodyDark = 0xFF8A6A1C;
        graphics.fill(px + 2, py, px + 5, py + 1, shackle);
        graphics.fill(px + 1, py + 1, px + 2, py + 3, shackle);
        graphics.fill(px + 5, py + 1, px + 6, py + 3, shackle);
        graphics.fill(px, py + 3, px + 7, py + 8, body);
        graphics.fill(px, py + 7, px + 7, py + 8, bodyDark);
        graphics.fill(px + 3, py + 4, px + 4, py + 6, bodyDark);
    }

    /**
     * §81 (2026-10-31, 実機レビュー「空のスロットに何を入れるのか全く分からない」):
     * faded silhouettes in the empty module and fuel slots.
     *
     * <p>§79 deleted the fuel slot's「レッドストーンを入れてください」hover because
     * gui-standards.md §2 only allows 名称 in a tooltip, and recorded a ghost item as the 補足提案
     * that would say the same thing without a word of text. This is that proposal, now that the
     * reviewer confirmed the slots are unreadable without it - and it is the same device §75 already
     * uses for an empty required pack slot, so the whole mod teaches empty slots the same way.</p>
     */
    private void renderToolSlotGhosts(GuiGraphics graphics, int x, int y) {
        for (int i = 0; i < menu.moduleSlotCount(); i++) {
            // A representative module, not a specific one: the slot takes any of the nine.
            drawSlotGhost(graphics, x, y, menu.slots.get(menu.inputSlotCount() + i),
                    ModItems.SPEED_MODULE_1.get());
        }
        drawSlotGhost(graphics, x, y, menu.slots.get(menu.fuelSlotIndex()), Items.REDSTONE);
    }

    /** §75/§81: one faded silhouette, washed toward the panel colour the way vanilla's recipe-book
     * ghosts read. Drawn above the slot bevel but under the veil/cursor layers. */
    private void drawSlotGhost(GuiGraphics graphics, int x, int y, net.minecraft.world.inventory.Slot slot, Item item) {
        if (!slot.getItem().isEmpty() || item == null) {
            return;
        }
        int sx = x + slot.x - 1;
        int sy = y + slot.y - 1;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 100);
        graphics.renderFakeItem(new ItemStack(item), sx + 1, sy + 1);
        graphics.pose().popPose();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xA8C6C6C6);
        graphics.pose().popPose();
    }

    /**
     * §74.2: the info band - three shared-progress bars on the left, the current research's card on
     * the right. Everything here is read from the scope's shared pool, never from this one lab.
     */
    private void renderInfoBand(GuiGraphics graphics, int x, int y) {
        int bandY = y + menu.infoY();
        TreeSyncPacket.NodeEntry node = selectedNodeEntry();

        GuiLayout.Rect card = ctx.part("card", imageWidth - 8 - CARD_SIZE, menu.infoY() + 4, CARD_SIZE, CARD_SIZE);
        this.cardX = x + card.x();
        this.cardY = y + card.y();

        if (node == null) {
            if (ctx.drawn("no_selection")) {
                GuiLayout.Rect r = ctx.part("no_selection", 8, menu.infoY() + 6, 0, 9);
                graphics.drawString(font, Component.translatable("gui.research_lib.node_info.no_selection"),
                        x + r.x(), y + r.y(), ctx.color("no_selection", 0x707070), false);
            }
            return;
        }

        // The card of what is being researched, drawn with the tree screen's own primitive.
        int level = ClientResearchProgress.currentLevel(node);
        List<ItemStack> packIcons = nodeCacheIcons; // §81: cached, see #refreshNodeCache
        String levelText = node.levels().isPresent() ? String.valueOf(level) : null;
        List<IconGridCell.CornerBadge> badges = new ArrayList<>();
        if (node.levels().map(ResearchLevels::infinite).orElse(false)) {
            badges.add(new IconGridCell.CornerBadge("∞", 0xFFFFFFFF, 0xFF2060C0));
        }
        if (ctx.drawn("card")) {
            IconGridCell.draw(graphics, font, nodeCacheCardIcon, cardX, cardY, card.w(), 0xFF2B2B2B,
                    List.of(new IconGridCell.Border(0xFF8B8B8B, 1)), null, false,
                    badges, 0, 0, levelText, packIcons);
        }

        int defaultBarWidth = (imageWidth - 8 - CARD_SIZE) - 6 - 8;
        GuiLayout.Rect researchBar = ctx.part("research_bar", 8, menu.infoY() + 4, defaultBarWidth, 10);
        GuiLayout.Rect productivityBar = ctx.part("productivity_bar", 8, menu.infoY() + 15, defaultBarWidth, 4);
        GuiLayout.Rect titleRow = ctx.part("research_title", 8, menu.infoY() + 22, defaultBarWidth, 9);
        int barX = x + researchBar.x();
        int barWidth = researchBar.w();

        if (node.scienceCost().isEmpty()) {
            // §81 (2026-10-31, レビュー「研究所のタイトルが打ち切られない分岐がある」): §80 put
            // its truncate on the bar branch's name row only, so a cost-only node - which returns
            // here - drew its raw title and ran straight through the card at local x=136 and out of
            // the panel. Same width the bar branch uses, because it is the same row.
            if (ctx.drawn("research_title")) {
                graphics.drawString(font, GuiText.truncate(font,
                                Component.translatable(node.title()).getString(), Math.max(0, titleRow.w())),
                        x + titleRow.x(), y + researchBar.y() + 2, ctx.color("research_title", 0x404040), false);
            }
            return;
        }

        long totalWork = ClientResearchProgress.totalWork(node);
        double work = ClientResearchProgress.smoothScienceWork(node);
        double overall = totalWork <= 0 ? 0 : Math.min(1.0, work / (double) totalWork);

        // 1) the whole research (shared). §75 (実機コメント「青のサイクルバーはいりません」): the cycle
        // bar that used to sit under it is gone - the per-slot bars already carry the cycle, and
        // they carry THIS machine's, which is the meaningful one now that §75 prepays.
        // §81 (レビュー「進捗バー内のパーセント文字が1pxバーの外に出る」): 9 -> 10px tall.
        // The percentage is drawn at the track's inner top edge (bandY+5) and a glyph box is 8px, so
        // a 9px bar - inner area bandY+5..bandY+12 - left the text exactly flush with the fill and
        // one pixel of it on the border. 10px makes the inner area bandY+5..bandY+13, so the text
        // sits inside with a pixel to spare below.
        if (ctx.drawn("research_bar")) {
            drawBar(graphics, barX, y + researchBar.y(), barWidth, researchBar.h(), overall, ctx.color("research_bar", COLOR_RESEARCH));
        }
        if (ctx.drawn("research_percent")) {
            String percent = Math.round(overall * 100) + "%";
            graphics.drawString(font, percent, barX + barWidth - font.width(percent) - 2, y + researchBar.y() + 1,
                    ctx.color("research_percent", 0xFFFFFFFF), false);
        }

        // 2) productivity - THIS lab's own bank (§75), drawn only when a module is actually in it.
        if (menu.blockEntity().hasProductivity() && ctx.drawn("productivity_bar")) {
            drawBar(graphics, x + productivityBar.x(), y + productivityBar.y(), productivityBar.w(), productivityBar.h(),
                    menu.blockEntity().productivityPermille() / 1000.0, ctx.color("productivity_bar", COLOR_PRODUCTIVITY));
        }

        // §79 (gui-standards.md §2「常時表示する情報量 = 2 基本」): the「サイクル x / y」counter used
        // to be printed under the bars. It is 詳細 by the standard - the bar and its percentage
        // already say how the machine is doing - so it is deleted outright rather than moved into a
        // hover, which the same section rules out (「ホバー説明は原則なし」).
        // §80 (ユーザー要望「研究機械に、研究中のノードのタイトルを表示して」): the research's name
        // comes back as a row under the bars. The same section allows 名称 explicitly, and a machine
        // that shows a percentage without saying what it is a percentage *of* was the complaint.
        // §81: the fourth copy of this ellipsis helper is gone - see client/ui/GuiText.
        if (ctx.drawn("research_title")) {
            graphics.drawString(font, GuiText.truncate(font, Component.translatable(node.title()).getString(), titleRow.w()),
                    x + titleRow.x(), y + titleRow.y(), ctx.color("research_title", 0x404040), false);
        }
    }

    private void drawBar(GuiGraphics graphics, int barX, int barY, int width, int height, double fraction, int color) {
        graphics.fill(barX, barY, barX + width, barY + height, ctx.color("bar_background", COLOR_BAR_BG));
        int filled = (int) Math.round((width - 2) * Math.max(0, Math.min(1.0, fraction)));
        if (filled > 0) {
            graphics.fill(barX + 1, barY + 1, barX + 1 + filled, barY + height - 1, color);
        }
    }

    private void renderEnergyBar(GuiGraphics graphics, int x, int y) {
        var fuelSlot = menu.slots.get(menu.fuelSlotIndex());
        GuiLayout.Rect energy = ctx.part("energy_bar", fuelSlot.x + SLOT_SIZE + 6, fuelSlot.y - 1, 6, SLOT_SIZE);
        int barX = x + energy.x();
        int barY = y + energy.y();
        int barWidth = energy.w();
        int barHeight = energy.h();
        this.energyBarX = barX;
        this.energyBarY = barY;
        this.energyBarWidth = barWidth;
        this.energyBarHeight = barHeight;
        int stored = menu.blockEntity().clientEnergyStored();
        int capacity = Math.max(1, menu.blockEntity().clientEnergyCapacity());
        graphics.fill(barX, barY, barX + barWidth, barY + barHeight, ctx.color("bar_background", COLOR_BAR_BG));
        // §81 (2026-10-31, 実機「電力ゲージが満タンでも赤」 + 満タンでもあり得ない表示):
        //  * the fill is now a 残量比 state colour (>50% green / >20% amber / below that red), which is
        //    what gui-standards.md §2「色・装飾 = 状態色のみ」asks a gauge to do. A permanently
        //    red gauge told the player nothing and actively mis-told them at a full buffer.
        //  * the `filled > 0` guard fixes a second bug visible at zero charge: the old expression
        //    `barY + barHeight - 0 + 1 .. barY + barHeight - 1` is an INVERTED rectangle (top below
        //    bottom), which painted a 2px red band one pixel BELOW the track - an empty lab looked
        //    like it had a sliver of charge hanging off the gauge.
        // The fill is measured against the track's 16px interior (barHeight - 2) so that a full
        // buffer reaches the top border exactly instead of overshooting it.
        float ratio = Mth.clamp(stored / (float) capacity, 0.0F, 1.0F);
        int filled = Math.round((barHeight - 2) * ratio);
        if (filled > 0) {
            int color = ctx.layout.hasColor("energy_bar") ? ctx.color("energy_bar", COLOR_ENERGY_HIGH)
                    : ratio > 0.5F ? COLOR_ENERGY_HIGH : (ratio > 0.2F ? COLOR_ENERGY_MID : COLOR_ENERGY_LOW);
            graphics.fill(barX + 1, barY + barHeight - 1 - filled, barX + barWidth - 1, barY + barHeight - 1, color);
        }
    }

    private void renderFuelProgress(GuiGraphics graphics, int x, int y) {
        var fuelSlot = menu.slots.get(menu.fuelSlotIndex());
        GuiLayout.Rect fuel = ctx.part("fuel_bar", fuelSlot.x - 5, fuelSlot.y - 1, 3, SLOT_SIZE);
        int total = Math.max(1, menu.blockEntity().fuelBurnTicksTotal());
        int remaining = menu.blockEntity().fuelBurnTicksRemaining();
        int height = fuel.h();
        int filled = Math.min(height, Math.round(height * (remaining / (float) total)));
        int barX = x + fuel.x();
        int barY = y + fuel.y();
        graphics.fill(barX, barY, barX + fuel.w(), barY + height, ctx.color("bar_background", COLOR_BAR_BG));
        graphics.fill(barX, barY + height - filled, barX + fuel.w(), barY + height, ctx.color("fuel_bar", 0xFFFF8800));
    }

    private void drawSlotOutline(GuiGraphics graphics, int bx, int by, int color) {
        graphics.fill(bx, by, bx + SLOT_SIZE, by + 1, color);
        graphics.fill(bx, by + SLOT_SIZE - 1, bx + SLOT_SIZE, by + SLOT_SIZE, color);
        graphics.fill(bx, by, bx + 1, by + SLOT_SIZE, color);
        graphics.fill(bx + SLOT_SIZE - 1, by, bx + SLOT_SIZE, by + SLOT_SIZE, color);
    }

    /** The items the research currently in progress actually wants. */
    private Set<Item> requiredPackItems(TreeSyncPacket.NodeEntry node) {
        Set<Item> items = new HashSet<>();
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

    /** §74.2: the item input slot {@code index} accepts, from the layout the server sent when the
     * menu opened - so an <em>empty</em> required slot can be flagged red, which §43's chip row had
     * to exist separately to say. */
    private Item acceptedItemOf(int index) {
        // §81: straight out of the cache #refreshAcceptedItems fills once per menu (was a
        // conversionOrder + map lookup per slot per frame).
        if (acceptedItems == null || index < 0 || index >= acceptedItems.length) {
            return null;
        }
        return acceptedItems[index];
    }

    private List<ItemStack> packIcons(TreeSyncPacket.NodeEntry node) {
        List<ItemStack> icons = new ArrayList<>();
        if (node == null || node.scienceCost().isEmpty()) {
            return icons;
        }
        for (ResourceLocation packId : node.scienceCost().get().packs()) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(packId);
            if (conversion != null && conversion.item().isPresent()) {
                icons.add(new ItemStack(BuiltInRegistries.ITEM.get(conversion.item().get())));
            }
        }
        return icons;
    }

    private TreeSyncPacket.NodeEntry selectedNodeEntry() {
        ResourceLocation selectedId = ClientResearchProgress.selectedNode();
        return selectedId == null ? null : ClientResearchTreeData.node(selectedId);
    }

    /** §74.2: the research card is a shortcut into the tree screen, focused on that node. */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        TreeSyncPacket.NodeEntry node = selectedNodeEntry();
        if (node != null && button == 0 && ctx.drawn("card")
                && mouseX >= cardX && mouseX < cardX + CARD_SIZE
                && mouseY >= cardY && mouseY < cardY + CARD_SIZE) {
            minecraft.setScreen(new ResearchTreeScreen(node.id()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        // §81: both of these have to run after the slot items are on screen - the veil because it
        // is meant to cover them, the help chip because it must not be covered by them.
        renderNonRequiredDimming(graphics);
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
        renderExtraTooltips(graphics, mouseX, mouseY);
        if (helpChipHovered) {
            graphics.renderComponentTooltip(font, helpLines(), mouseX, mouseY);
        }
    }

    @Override
    public void removed() {
        super.removed();
        MachineGuiHooks.get().closed(ctx);
    }

    /** §81: bounds of the help chip, in the title row's right-hand corner (local x 159..168, y
     * 5..14). It clears the pack row, whose first cell starts at local y 19. */
    private int[] helpChipRect() {
        GuiLayout.Rect r = ctx.part("help", imageWidth - 8 - HELP_CHIP_SIZE, 5, HELP_CHIP_SIZE, HELP_CHIP_SIZE);
        return new int[]{leftPos + r.x(), topPos + r.y(), r.w(), r.h()};
    }

    /** §81 (gui-standards.md §2「初見向けの案内 = ？ボタンのみ」): the lab's "?" chip. */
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

    /** §81: what the chip says - the three things the lab's slots cannot say for themselves, one
     * short line each. Kept to the machine's own operation; nothing about the research system at
     * large, which is the tree screen's own chip's job. */
    private List<Component> helpLines() {
        return List.of(
                Component.translatable("gui.research_lib.lab_help.title"),
                Component.translatable("gui.research_lib.lab_help.packs").withStyle(net.minecraft.ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.lab_help.fuel").withStyle(net.minecraft.ChatFormatting.GRAY),
                Component.translatable("gui.research_lib.lab_help.modules").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private void renderExtraTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (helpChipHovered) {
            return; // §81: the chip's own tooltip is drawn by #render
        }
        if (ctx.drawn("energy_bar") && within(mouseX, mouseY, energyBarX, energyBarY, energyBarWidth, energyBarHeight)) {
            int stored = menu.blockEntity().clientEnergyStored();
            int capacity = menu.blockEntity().clientEnergyCapacity();
            graphics.renderTooltip(font, Component.translatable("gui.research_lib.energy_tooltip", stored, capacity), mouseX, mouseY);
            return;
        }
        // §79: the empty fuel slot's「レッドストーンを入れてください」hint is gone - that is a 1行説明,
        // which gui-standards.md §2 excludes (「許されるのは名称のみ」). A ghost silhouette would say
        // the same thing without text; it is raised as a 補足提案 rather than added here, per §7
        // 「足したい要素は提案として別に書く」.
        TreeSyncPacket.NodeEntry node = selectedNodeEntry();
        if (node == null || node.scienceCost().isEmpty()) {
            return;
        }
        if (ctx.drawn("card") && within(mouseX, mouseY, cardX, cardY, CARD_SIZE, CARD_SIZE)) {
            graphics.renderTooltip(font, Component.translatable(node.title()), mouseX, mouseY);
            return;
        }
        // §79: the progress bar's「◯秒 / ◯秒」hover is gone for the same reason - a 1行説明 on hover
        // is outside what gui-standards.md §2 allows. The energy gauge above keeps its FE figure by
        // explicit exception (it is what tells the player how long the lab can still run).
    }

    private boolean within(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** §79 (gui-standards.md §4 #7「タイトルのみ」): the window title names the block and stays;
     * the「インベントリ」caption is a second label for something the player already knows. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (ctx.drawn("title")) {
            GuiLayout.Rect r = ctx.part("title", 8, 6, 0, 9);
            graphics.drawString(font, title, r.x(), r.y(), ctx.color("title", 0x404040), false);
        }
    }
}
