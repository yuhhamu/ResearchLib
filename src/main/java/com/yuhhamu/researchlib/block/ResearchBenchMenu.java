package com.yuhhamu.researchlib.block;

import com.yuhhamu.researchlib.core.data.ResearchConversion;
import com.yuhhamu.researchlib.core.pack.PackMenus;
import com.yuhhamu.researchlib.registry.ModBlocks;
import com.yuhhamu.researchlib.registry.ModMenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Single-slot container menu for the research bench (design doc &sect;6.12's "primitive" GUI,
 * re-laid-out by &sect;46).
 *
 * <p>Also tracks GUI viewers for {@link ResearchBenchBlockEntity}'s auto-crank/QTE processing: the
 * constructor registers the opening player as a viewer (server-side only - the menu is constructed
 * on both sides, but only the server-side {@link ResearchBenchBlockEntity} instance's viewer set is
 * authoritative), and {@link #removed(Player)} unregisters them when the GUI closes.</p>
 */
public class ResearchBenchMenu extends AbstractContainerMenu {

    /** &sect;75 (2026-09-28, 実機スクリーンショットで「インベントリ」ラベルにコスト行・バーが
     * かぶっていた): 112 -> 124. The header has to clear the tallest content it can hold -
     * one cost line per required pack, the shared research bar, the "◯秒 / ◯秒" line and the
     * cycle count - and at 112 the last of those landed on the player-inventory label.
     *
     * &sect;46: fixed height (px) reserved above the player inventory for the consolidated
     * "machine header" (title, selected-node icon/name, the pack-input slot itself, the QTE bar,
     * the crank button, the cost/warning line, and the cycle progress bar/text) - see design doc
     * &sect;46. Replaces &sect;43/&sect;44's appended info band below the inventory and &sect;44's
     * below-title single-slot row (the slot now lives inside this header, alongside the rest of the
     * machine's UI, per user request). */
    /** §79 (2026-10-31, gui-standards.md §2「常時表示する情報量 = 2 基本」): 124 -> 66. The header
     * no longer carries the research's name, a cost line, a「◯秒 / ◯秒」line or a cycle counter -
     * only the card, the pack slot, one bar and the QTE row - so the reserved height collapses. */
    public static final int HEADER_HEIGHT = 66;
    /** &sect;46: the pack-input slot sits inside the header's first row, right-aligned next to the
     * selected-node icon/title (was a lone row directly under the title in &sect;44). */
    private static final int SLOT_X = 152;
    private static final int SLOT_Y = 18;

    private final ResearchBenchBlockEntity blockEntity;
    private final int imageHeight;

    public ResearchBenchMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, resolveBlockEntity(playerInventory, buf));
    }

    public ResearchBenchMenu(int containerId, Inventory playerInventory, ResearchBenchBlockEntity blockEntity) {
        super(ModMenuTypes.RESEARCH_BENCH.get(), containerId);
        this.blockEntity = blockEntity;

        addSlot(new SlotItemHandler(blockEntity.slot(), 0, SLOT_X, SLOT_Y));
        addDataSlots(blockEntity.progressData()); // §43: cycle progress bar sync (design doc §43)

        // §46: player inventory now starts right below the fixed-height header instead of below a
        // vanilla-grid slot row (see HEADER_HEIGHT) - 6px gap + the label's own 10px row, matching
        // ResearchLabMenu's spacing.
        // §79 (gui-standards.md §4 #7): the「インベントリ」caption is gone, and its 10px row with it.
        int invY = HEADER_HEIGHT + 6;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
            }
        }
        int hotbarY = invY + 58;
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, hotbarY));
        }
        this.imageHeight = invY + 58 + 18 + 7;

        if (!playerInventory.player.level().isClientSide()) {
            blockEntity.addViewer(playerInventory.player.getUUID());
        }
    }

    private static ResearchBenchBlockEntity resolveBlockEntity(Inventory playerInventory, FriendlyByteBuf buf) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(buf.readBlockPos());
        if (be instanceof ResearchBenchBlockEntity benchBlockEntity) {
            // §53: the buffer also carries the bench's accepted-item matcher, so a dedicated
            // server's client can validate slot placement (see
            // ResearchBenchBlockEntity#applyClientAcceptedInput).
            benchBlockEntity.applyClientAcceptedInput(buf.readBoolean() ? ResearchConversion.readInput(buf) : null);
            return benchBlockEntity;
        }
        throw new IllegalStateException("Menu opened for a position without a ResearchBenchBlockEntity: " + be);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == 0) {
                if (!moveItemStackTo(stackInSlot, 1, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // §84: through the pack handler, so a pack merges onto a partly-used one.
                PackMenus.quickMoveInto(slot, blockEntity.slot(), player);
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

    /** §84: packs on the cursor merge onto a partly-used pack in the slot instead of swapping. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (PackMenus.mergeCarried(this, slotId, button, clickType, 0, 1, blockEntity.slot())) {
            broadcastChanges();
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(
                ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                player,
                ModBlocks.RESEARCH_BENCH.get()
        );
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) {
            blockEntity.removeViewer(player.getUUID());
        }
    }

    /**
     * §81 (2026-10-31, レビュー「研究台の imageHeight が Menu のスロット配置より10px過大」):
     * the panel's height, derived from the very arithmetic that placed the slots.
     *
     * <p>{@code ResearchBenchScreen} kept its own copy of this calculation and §79 only updated one
     * of the two: the menu dropped the「インベントリ」label's 10px row, the screen did not, so the
     * screen believed the panel was 165px when the slots fitted in 155. Since
     * {@code AbstractContainerScreen} centres by {@code (height - imageHeight) / 2}, those 10px of
     * phantom padding at the bottom also pushed the whole GUI 5px above true centre. This is the
     * same single-source-of-truth fix §74.2 already applied to {@link ResearchLabMenu#imageHeight()}
     * after the same two-copies-drifted bug.</p>
     */
    public int imageHeight() {
        return imageHeight;
    }

    public ResearchBenchBlockEntity blockEntity() {
        return blockEntity;
    }
}
