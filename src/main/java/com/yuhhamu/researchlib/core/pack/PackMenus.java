package com.yuhhamu.researchlib.core.pack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/**
 * §84: the two places a menu moves packs INTO a {@link PackItemHandler} by itself instead of asking
 * the handler - and therefore compares full NBT and refuses to put a pack onto a partly-used one.
 */
public final class PackMenus {

    private PackMenus() {
    }

    /**
     * Left/right click with packs on the cursor onto a pack slot whose stack differs only in wear:
     * vanilla would swap the two stacks, so the click is answered by the handler's merging insert
     * instead (all of them / one). Returns {@code true} when the click was handled here.
     */
    public static boolean mergeCarried(AbstractContainerMenu menu, int slotId, int button, ClickType clickType,
                                       int firstPackSlot, int packSlotCount, IItemHandler handler) {
        if (clickType != ClickType.PICKUP || (button != 0 && button != 1)
                || slotId < firstPackSlot || slotId >= firstPackSlot + packSlotCount) {
            return false;
        }
        Slot slot = menu.slots.get(slotId);
        ItemStack carried = menu.getCarried();
        ItemStack inSlot = slot.getItem();
        if (carried.isEmpty() || inSlot.isEmpty() || ItemStack.isSameItemSameTags(carried, inSlot)
                || !PackWear.sameIgnoringWear(carried, inSlot)) {
            return false; // vanilla handles everything else correctly
        }
        int index = slot.getContainerSlot();
        if (button == 0 || carried.getCount() == 1) {
            menu.setCarried(handler.insertItem(index, carried, false));
        } else {
            ItemStack one = carried.copyWithCount(1); // §86: the worn pack leaves the cursor first
            if (handler.insertItem(index, one, false).isEmpty()) {
                ItemStack rest = PackWear.withoutWear(carried.copy());
                rest.shrink(1);
                menu.setCarried(rest);
            }
        }
        return true;
    }

    /**
     * §85: {@code a} and {@code b} are the same pack and differ ONLY in wear - the one case vanilla
     * refuses to stack (the nonce makes every partial stack's NBT unique) and our mixins stack instead.
     * False for everything else, so ordinary items never take this path.
     */
    public static boolean canWearMerge(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && !ItemStack.isSameItemSameTags(a, b)
                && PackWear.sameIgnoringWear(a, b);
    }

    /**
     * §85: {@code dest} with {@code n} packs of {@code src} added; {@code src} is shrunk by {@code n}.
     * The partly-used pack of {@code src} is always among the packs taken (§86, ユーザー要望「アイテムを
     * 取得するとき、耐久が減っている者から取得してください」): the wears add up, and what stays in
     * {@code src} is whole packs.
     */
    public static ItemStack takeInto(ItemStack dest, ItemStack src, int n) {
        int taken = Math.min(n, src.getCount());
        ItemStack result = PackWear.merged(dest, src.copyWithCount(taken));
        src.shrink(taken);
        PackWear.clear(src);
        return result;
    }

    /** Shift-click into the pack slots: every slot is offered the stack through the handler. */
    public static ItemStack insertAll(IItemHandler handler, ItemStack stack) {
        ItemStack remainder = stack;
        for (int i = 0; i < handler.getSlots() && !remainder.isEmpty(); i++) {
            remainder = handler.insertItem(i, remainder, false);
        }
        return remainder;
    }

    /** Player-inventory slot → pack slots for {@code quickMoveStack}: true when anything moved. */
    public static boolean quickMoveInto(Slot from, IItemHandler handler, Player player) {
        ItemStack stack = from.getItem();
        ItemStack remainder = insertAll(handler, stack.copy());
        if (remainder.getCount() == stack.getCount()) {
            return false;
        }
        from.set(remainder);
        return true;
    }
}
