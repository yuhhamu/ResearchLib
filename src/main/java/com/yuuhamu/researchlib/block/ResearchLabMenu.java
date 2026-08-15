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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/** Dynamic-slot-count container menu for the research lab (design doc ﾂｧ6.7). */
public class ResearchLabMenu extends AbstractContainerMenu {

    private final ResearchLabBlockEntity blockEntity;
    private final int inputSlotCount;
    private final int moduleSlotCount;
    private final int fuelSlotIndex;

    public ResearchLabMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, resolveBlockEntity(playerInventory, buf));
    }

    public ResearchLabMenu(int containerId, Inventory playerInventory, ResearchLabBlockEntity blockEntity) {
        super(ModMenuTypes.RESEARCH_LAB.get(), containerId);
        this.blockEntity = blockEntity;
        this.inputSlotCount = blockEntity.inputSlots().getSlots();
        this.moduleSlotCount = blockEntity.moduleSlots().getSlots();

        int x = 8;
        int y = 18;
        for (int i = 0; i < inputSlotCount; i++) {
            addSlot(new SlotItemHandler(blockEntity.inputSlots(), i, x + (i % 9) * 18, y + (i / 9) * 18));
        }
        int moduleRowY = y + (((inputSlotCount + 8) / 9) * 18) + 8;
        for (int i = 0; i < moduleSlotCount; i++) {
            addSlot(new SlotItemHandler(blockEntity.moduleSlots(), i, x + i * 18, moduleRowY));
        }
        addSlot(new SlotItemHandler(blockEntity.fuelSlot(), 0, x + moduleSlotCount * 18 + 22, moduleRowY));
        this.fuelSlotIndex = inputSlotCount + moduleSlotCount;

        int invY = moduleRowY + 26;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
            }
        }
        int hotbarY = invY + 58;
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, hotbarY));
        }
        addDataSlots(blockEntity.energyData());
    }

    private static ResearchLabBlockEntity resolveBlockEntity(Inventory playerInventory, FriendlyByteBuf buf) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(buf.readBlockPos());
        if (be instanceof ResearchLabBlockEntity labBlockEntity) {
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
            } else if (stackInSlot.getItem() == Items.REDSTONE) {
                if (!moveItemStackTo(stackInSlot, fuelSlotIndex, fuelSlotIndex + 1, false)) {
                    if (!moveItemStackTo(stackInSlot, 0, inputSlotCount, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            } else if (!moveItemStackTo(stackInSlot, 0, inputSlotCount, false)) {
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
                ModBlocks.RESEARCH_LAB.get()
        );
    }

    public int fuelSlotIndex() {
        return fuelSlotIndex;
    }

    public ResearchLabBlockEntity blockEntity() {
        return blockEntity;
    }
}
