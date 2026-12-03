package com.yuhhamu.researchlib.core.pack;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

/**
 * §84: an {@link ItemStackHandler} for science-pack slots that understands {@link PackWear}.
 *
 * <ul>
 *   <li><b>Insert</b> merges a pack into a slot whose top is partly used (and a partly-used pack
 *       into a whole stack), adding the wear up. The stock handler compares full NBT, so a hopper or
 *       an AE2 export bus could never top up a slot that was mid-pack - the slot would drain to its
 *       last, partial pack before accepting anything again.</li>
 *   <li><b>Extract</b> of part of a stack hands out the partly-used pack first (§86) and leaves
 *       whole packs in the slot. The stock handler copies the NBT onto both halves, i.e. duplicates
 *       the wear.</li>
 * </ul>
 * Everything else (validity, slot limits, serialization, change callbacks) is the stock handler's.
 */
public class PackItemHandler extends ItemStackHandler {

    public PackItemHandler(int size) {
        super(size);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!isItemValid(slot, stack)) {
            return stack;
        }
        validateSlotIndex(slot);
        ItemStack existing = this.stacks.get(slot);
        int limit = getStackLimit(slot, stack);
        if (!existing.isEmpty()) {
            if (!PackWear.sameIgnoringWear(stack, existing)) {
                return stack;
            }
            limit -= existing.getCount();
        }
        if (limit <= 0) {
            return stack;
        }
        int toMove = Math.min(limit, stack.getCount());
        boolean all = toMove == stack.getCount();
        // Moving only part of a partly-used stack: the worn pack goes first (§86), the rest is whole.
        ItemStack moving = stack.copyWithCount(toMove);
        if (!simulate) {
            this.stacks.set(slot, existing.isEmpty() ? moving : PackWear.merged(existing, moving));
            onContentsChanged(slot);
        }
        return all ? ItemStack.EMPTY : PackWear.withoutWear(stack.copyWithCount(stack.getCount() - toMove));
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        validateSlotIndex(slot);
        ItemStack existing = this.stacks.get(slot);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int toExtract = Math.min(amount, existing.getMaxStackSize());
        if (existing.getCount() <= toExtract) {
            if (simulate) {
                return existing.copy();
            }
            this.stacks.set(slot, ItemStack.EMPTY);
            onContentsChanged(slot);
            return existing;
        }
        ItemStack out = existing.copyWithCount(toExtract); // §86: the worn pack leaves first
        if (!simulate) {
            this.stacks.set(slot, PackWear.withoutWear(existing.copyWithCount(existing.getCount() - toExtract)));
            onContentsChanged(slot);
        }
        return out;
    }
}
