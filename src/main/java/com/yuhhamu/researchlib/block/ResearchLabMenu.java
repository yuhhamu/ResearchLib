package com.yuhhamu.researchlib.block;

import com.yuhhamu.researchlib.core.gui.GuiLayout;
import com.yuhhamu.researchlib.core.gui.GuiLayouts;

import com.mojang.datafixers.util.Either;
import com.yuhhamu.researchlib.core.data.ResearchConversion;
import com.yuhhamu.researchlib.core.pack.PackMenus;
import com.yuhhamu.researchlib.item.ResearchModuleItem;
import com.yuhhamu.researchlib.registry.ModBlocks;
import com.yuhhamu.researchlib.registry.ModMenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

/** Dynamic-slot-count container menu for the research lab (design doc &sect;6.7, re-laid-out by &sect;46). */
public class ResearchLabMenu extends AbstractContainerMenu {

    /** &sect;46: fixed height (px) reserved above the slot grid for the consolidated "machine
     * header". &sect;74.2 turned the layout upside down (see the constructor) and this constant is
     * no longer used for placement - kept only because it is part of this class's published surface. */
    public static final int HEADER_HEIGHT = 84;

    /** &sect;74.2: y of the first science-pack slot row - straight under the title, because in
     * Factorio's lab the science packs are the top of the window. */
    public static final int PACK_ROW_Y = 20;

    /** §81 (2026-10-31, レビュー「パック行が2行以上になると、1行目のサイクルバーが
     * 2行目のスロット背景に2px重なる」): 18 -> 21 px between pack rows. A pack row is not
     * 18px tall: {@code ResearchLabScreen#renderPackSlotDecorations} draws the per-slot cycle bar in
     * the 2px immediately under each slot's 18px cell, and the cell itself starts 1px above the
     * slot's own y - so one row occupies {@code slot.y - 1 .. slot.y + 19}. At a stride of 18 the
     * next row's cell began at {@code slot.y + 17}, i.e. two rows into the bar it was supposed to
     * sit below. 21 leaves the bar its 2px plus a 1px gap. Only the stride changed; the slots keep
     * wrapping every 9, so a modpack's extra packs still simply lengthen the band. */
    private static final int PACK_ROW_STRIDE = 21;

    /** §81: how far right the fuel slot may be placed before its two gauges leave the 176px panel.
     * {@code ResearchLabScreen#renderEnergyBar} puts a 6px gauge at {@code fuelSlot.x + 18 + 6}, so
     * the right-most pixel it touches is {@code 8 + col * 18 + 30}; at col 8 that is 182 - past the
     * panel's own right edge. col 7 ends at 164 and is the last column that fits. */
    private static final int FUEL_MAX_COL = 7;

    /** &sect;74.2: height of the info band between the pack rows and the module row - the shared
     * research bar, the cycle bar, the productivity bar and the current research's card. */
    /** §79 (2026-10-31, gui-standards.md §2): 46 -> 38. The band lost the「サイクル x / y」row and
     * the research's name, so it only has to clear the card any more. */
    public static final int INFO_HEIGHT = 38;

    private final ResearchLabBlockEntity blockEntity;
    private final int inputSlotCount;
    private final int moduleSlotCount;
    private final int fuelSlotIndex;
    private final int gridRows;
    private final int inputRows;
    private final int infoY;
    private final int moduleRowY;
    private final int invLabelY;
    private final int invY;
    private final int imageHeight;
    private final int imageWidth;
    private final GuiLayout layout;

    public ResearchLabMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, resolveBlockEntity(playerInventory, buf));
    }

    public ResearchLabMenu(int containerId, Inventory playerInventory, ResearchLabBlockEntity blockEntity) {
        super(ModMenuTypes.RESEARCH_LAB.get(), containerId);
        this.blockEntity = blockEntity;
        this.inputSlotCount = blockEntity.inputSlots().getSlots();
        this.moduleSlotCount = blockEntity.moduleSlots().getSlots();

        // §74.2 (2026-09-28, ユーザー要望「研究台と研究所のGUIを完全に作り直してください」+ 提示された
        // Factorio実機のラボGUI): the layout is rebuilt top-down in Factorio's own order -
        //   1. the science pack slots, right under the title;
        //   2. an info band: the shared research bar, the cycle bar, the productivity bar, and the
        //      card of whatever is being researched;
        //   3. the module + fuel row;
        //   4. the player inventory.
        // §46's arrangement was the opposite (an 84px info header, THEN the slots), which pushed the
        // packs into the middle of the window and left the machine reading bottom-up.
        //
        // The pack row is deliberately laid out for an arbitrary, growing number of slots: there is
        // one slot per accepted `research_conversion` and a modpack adding a science pack simply
        // makes the row longer, wrapping every 9 (user note: 「そのゲームに存在するすべてのサイエンス
        // パックが1スロット分だけ用意され、modなどで追加された場合も自動で増えます」). Everything below
        // it is positioned from the resulting row count rather than from a constant.
        this.layout = GuiLayouts.get(blockEntity.getBlockState().getBlock());
        int x = 8;
        this.inputRows = Math.max(1, (inputSlotCount + 8) / 9); // ceil(inputSlotCount / 9)
        GuiLayout.Grid packGrid = layout.packSlots() != null ? layout.packSlots()
                : new GuiLayout.Grid(x, PACK_ROW_Y, 9, 18, PACK_ROW_STRIDE);
        for (int i = 0; i < inputSlotCount; i++) {
            addSlot(new SlotItemHandler(blockEntity.inputSlots(), i, packGrid.slotX(i), packGrid.slotY(i)));
        }
        // §81: the band ends below the LAST row's cell and its cycle bar, not "inputRows strides
        // down" - the stride includes the gap that only exists between rows.
        this.infoY = PACK_ROW_Y + (inputRows - 1) * PACK_ROW_STRIDE + 18 + 3;
        int moduleRowY = infoY + INFO_HEIGHT + 3;
        this.moduleRowY = moduleRowY;
        // §81 (レビュー「モジュール行が x + i*18 の一直線で折り返さない」): the module slots
        // wrap every 9 exactly like the pack rows above. research_lab_tier's module_slots is
        // datapack-controlled, and the old straight line put the 7th slot's energy gauge - and the
        // 8th slot itself - outside the 176px panel, where they are simply unreachable.
        int moduleRows = moduleSlotCount <= 0 ? 0 : (moduleSlotCount + 8) / 9;
        GuiLayout.Grid moduleGrid = layout.moduleSlots() != null ? layout.moduleSlots()
                : new GuiLayout.Grid(x, moduleRowY, 9, 18, 18);
        for (int i = 0; i < moduleSlotCount; i++) {
            addSlot(new SlotItemHandler(blockEntity.moduleSlots(), i, moduleGrid.slotX(i), moduleGrid.slotY(i)));
        }
        // one empty grid column between modules and the fuel slot, used by the energy/fuel gauges
        // (ResearchLabScreen#renderEnergyBar/renderFuelProgress) - deliberately not a slot, so §46's
        // per-slot background blit correctly leaves it as plain panel instead of a fake slot cell.
        // §81: when that column (or the gauges hanging off it) would leave the panel, the fuel slot
        // drops to a row of its own under the modules instead of being drawn off-screen.
        int lastModuleRowCount = moduleSlotCount - Math.max(0, moduleRows - 1) * 9;
        int fuelCol = lastModuleRowCount + 1;
        int fuelRow = Math.max(0, moduleRows - 1);
        if (fuelCol > FUEL_MAX_COL) {
            fuelCol = 0;
            fuelRow = moduleRows;
        }
        GuiLayout.Point fuel = layout.fuelSlot() != null ? layout.fuelSlot()
                : new GuiLayout.Point(x + fuelCol * 18, moduleRowY + fuelRow * 18);
        addSlot(new SlotItemHandler(blockEntity.fuelSlot(), 0, fuel.x(), fuel.y()));
        this.fuelSlotIndex = inputSlotCount + moduleSlotCount;
        int moduleBandRows = fuelRow + 1;
        this.gridRows = inputRows + moduleBandRows; // kept for the screen's old API

        // §74.2: the inventory follows the module row, which itself followed the info band.
        // §79 (gui-standards.md §4 #7「画面・カードの説明文 = タイトルのみ」): the「インベントリ」
        // caption is no longer drawn, so its 10px row goes with it. invLabelY keeps its accessor and
        // now simply reports the inventory's own y.
        int defaultInvY = moduleRowY + moduleBandRows * 18 + 6;
        int invX = layout.inventory() != null ? layout.inventory().x() : 8;
        int invY = layout.inventory() != null ? layout.inventory().y() : defaultInvY;
        this.invLabelY = invY;
        this.invY = invY;
        this.imageWidth = layout.width(176);
        this.imageHeight = layout.height(invY + 58 + 18 + 7);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, invX + col * 18, invY + row * 18));
            }
        }
        int hotbarY = invY + 58;
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, invX + col * 18, hotbarY));
        }
        addDataSlots(blockEntity.energyData());
        addDataSlots(blockEntity.scienceProgressData()); // §43: cycle progress bar sync (design doc §43)
    }

    /**
     * &sect;53 (2026-09-08): the open buffer now carries the server's authoritative slot layout
     * (input conversion ids + their accepted-item matchers, and the module slot count) on top of
     * the block position, because a dedicated server's client has no {@code ResearchDataManager}
     * content and would otherwise build this menu against a 0-slot input handler - see
     * {@link ResearchLabBlockEntity#applyClientSlotLayout}. Runs before the delegated constructor
     * body, so the block entity is already resized by the time slots are added.
     */
    private static ResearchLabBlockEntity resolveBlockEntity(Inventory playerInventory, FriendlyByteBuf buf) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(buf.readBlockPos());
        if (be instanceof ResearchLabBlockEntity labBlockEntity) {
            labBlockEntity.applyClientSlotLayout(buf);
            return labBlockEntity;
        }
        throw new IllegalStateException("Menu opened for a position without a ResearchLabBlockEntity: " + be);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            int containerSlots = inputSlotCount + moduleSlotCount + 1;
            if (index < containerSlots) {
                if (!moveItemStackTo(stackInSlot, containerSlots, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (stackInSlot.getItem() instanceof ResearchModuleItem) {
                // §87 (ユーザー要望「Shiftクリックで挿入できるようにしてください」): modules go to the
                // module slots, one per slot (the handler's limit); doClick's QUICK_MOVE loop fills
                // the next free slot on each pass.
                if (moduleSlotCount <= 0
                        || !moveItemStackTo(stackInSlot, inputSlotCount, inputSlotCount + moduleSlotCount, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (stackInSlot.getItem() == Items.REDSTONE) {
                if (!moveItemStackTo(stackInSlot, fuelSlotIndex, fuelSlotIndex + 1, false)) {
                    if (!PackMenus.quickMoveInto(slot, blockEntity.packSlots().prioritizedView(), player)) {
                        return ItemStack.EMPTY;
                    }
                    return ItemStack.EMPTY; // §84: quickMoveInto already updated the slot
                }
            } else {
                // §84: through the pack handler, so a pack merges onto a partly-used one in the slot
                // (vanilla's moveItemStackTo compares full NBT and would only find empty slots).
                if (!PackMenus.quickMoveInto(slot, blockEntity.packSlots().prioritizedView(), player)) {
                    return ItemStack.EMPTY;
                }
                return ItemStack.EMPTY;
            }
            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    /** §84: packs on the cursor merge onto a partly-used pack in a pack slot instead of swapping. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (PackMenus.mergeCarried(this, slotId, button, clickType, 0, inputSlotCount, blockEntity.inputSlots())) {
            broadcastChanges();
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public boolean stillValid(Player player) {
        return MachineMenus.stillValid(blockEntity, player);
    }

    public int fuelSlotIndex() {
        return fuelSlotIndex;
    }

    /** &sect;47: number of leading {@link #slots} entries that back {@code blockEntity.inputSlots()}
     * (indices {@code [0, inputSlotCount())}), added so {@code ResearchLabScreen} can identify the
     * science-pack input slots by index instead of comparing {@code Slot.container} - see design doc
     * &sect;47 for why the container-identity comparison never worked (Forge's {@code
     * SlotItemHandler} always sets the inherited {@code Slot.container} field to a shared dummy
     * {@code SimpleContainer}, never to the actual {@link net.minecraftforge.items.IItemHandler}). */
    public int inputSlotCount() {
        return inputSlotCount;
    }

    /** §81: how many module slots this tier has - the screen needs it to find the module slots by
     * index (they sit right after the input slots) when drawing their empty-slot silhouettes. */
    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    /** &sect;44: number of vanilla 18px grid rows the functional slots occupy (see {@link #gridRows}). */
    public int gridRows() {
        return gridRows;
    }

    /** &sect;74.2: how many 18px rows the science-pack slots occupy (grows with the pack count). */
    public int inputRows() {
        return inputRows;
    }

    /** &sect;74.2: top of the info band (bars + current research card). */
    public int infoY() {
        return infoY;
    }

    /** &sect;74.2: y of the module/fuel row. */
    public int moduleRowY() {
        return moduleRowY;
    }

    /** &sect;74.2: y of the "\u30a4\u30f3\u30d9\u30f3\u30c8\u30ea" label. */
    public int invLabelY() {
        return invLabelY;
    }

    /** &sect;74.2: y of the player inventory's first row. */
    public int invY() {
        return invY;
    }

    /** &sect;74.2: the whole panel's height, derived from the slot layout above rather than
     * recomputed by the screen from the same constants (which is how &sect;46's two copies of this
     * arithmetic could - and did - drift apart). */
    public int imageHeight() {
        return imageHeight;
    }

    public int imageWidth() {
        return imageWidth;
    }

    public GuiLayout layout() {
        return layout;
    }

    public ResearchLabBlockEntity blockEntity() {
        return blockEntity;
    }
}
