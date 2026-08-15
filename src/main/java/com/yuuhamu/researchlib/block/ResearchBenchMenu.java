package com.yuuhamu.researchlib.block;

import com.yuuhamu.researchlib.registry.ModBlocks;
import com.yuuhamu.researchlib.registry.ModMenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Single-slot container menu for the research bench (design doc &sect;6.12's "primitive" GUI).
 *
 * <p>Also tracks GUI viewers for {@link ResearchBenchBlockEntity}'s auto-crank/QTE processing: the
 * constructor registers the opening player as a viewer (server-side only - the menu is constructed
 * on both sides, but only the server-side {@link ResearchBenchBlockEntity} instance's viewer set is
 * authoritative), and {@link #removed(Player)} unregisters them when the GUI closes.</p>
 */
public class ResearchBenchMenu extends AbstractContainerMenu {

    private static final int SLOT_X = 80;
    private static final int SLOT_Y = 35;

    private final ResearchBenchBlockEntity blockEntity;

    public ResearchBenchMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, resolveBlockEntity(playerInventory, buf));
    }

    public ResearchBenchMenu(int containerId, Inventory playerInventory, ResearchBenchBlockEntity blockEntity) {
        super(ModMenuTypes.RESEARCH_BENCH.get(), containerId);
        this.blockEntity = blockEntity;

        addSlot(new SlotItemHandler(blockEntity.slot(), 0, SLOT_X, SLOT_Y));

        int invY = SLOT_Y + 40;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
            }
        }
        int hotbarY = invY + 58;
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, hotbarY));
        }

        if (!playerInventory.player.level().isClientSide()) {
            blockEntity.addViewer(playerInventory.player.getUUID());
        }
    }

    private static ResearchBenchBlockEntity resolveBlockEntity(Inventory playerInventory, FriendlyByteBuf buf) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(buf.readBlockPos());
        if (be instanceof ResearchBenchBlockEntity benchBlockEntity) {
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
            } else if (!moveItemStackTo(stackInSlot, 0, 1, false)) {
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

    public ResearchBenchBlockEntity blockEntity() {
        return blockEntity;
    }
}
