package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.pack.PackMenus;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * §85 (2026-12-03, ユーザー報告「手元でのスタックができません」): partly-used science packs
 * ({@code PackWear}) stack in every container, the player's inventory included.
 *
 * <p>A partial stack's NBT carries a random nonce, so vanilla's "same item, same tags" test never
 * matches it: a click swapped the two stacks and shift-click looked for an empty slot. Both paths
 * now first merge into a stack that differs from the moving one only in wear, adding the wear up
 * ({@code PackWear#merged}). Every other item fails {@link PackMenus#canWearMerge} and is left to
 * vanilla untouched.</p>
 */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Unique
    private boolean researchlib$movedPacks;

    /** Left click: all of the cursor (as far as it fits). Right click: one pack. */
    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void researchlib$mergeCarriedPacks(int slotId, int button, ClickType clickType, Player player,
                                               CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (clickType != ClickType.PICKUP || (button != 0 && button != 1)
                || slotId < 0 || slotId >= menu.slots.size()) {
            return;
        }
        Slot slot = menu.slots.get(slotId);
        ItemStack carried = menu.getCarried();
        ItemStack inSlot = slot.getItem();
        if (!PackMenus.canWearMerge(carried, inSlot) || !slot.mayPlace(carried) || !slot.mayPickup(player)) {
            return;
        }
        int space = slot.getMaxStackSize(carried) - inSlot.getCount();
        if (space <= 0) {
            return; // full: vanilla's swap is the right answer
        }
        ItemStack cursor = carried.copy();
        int n = Math.min(space, button == 0 ? cursor.getCount() : 1);
        slot.set(PackMenus.takeInto(inSlot, cursor, n));
        menu.setCarried(cursor.isEmpty() ? ItemStack.EMPTY : cursor);
        ci.cancel();
    }

    /** Shift-click (and every other quick move): merge into wear-differing stacks of the range first. */
    @Inject(method = "moveItemStackTo", at = @At("HEAD"), cancellable = true)
    private void researchlib$premergePacks(ItemStack stack, int start, int end, boolean reverse,
                                           CallbackInfoReturnable<Boolean> cir) {
        researchlib$movedPacks = false;
        if (stack.isEmpty()) {
            return;
        }
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        int count = end - start;
        for (int k = 0; k < count && !stack.isEmpty(); k++) {
            int index = reverse ? end - 1 - k : start + k;
            if (index < 0 || index >= menu.slots.size()) {
                continue;
            }
            Slot slot = menu.slots.get(index);
            ItemStack target = slot.getItem();
            if (!PackMenus.canWearMerge(stack, target) || !slot.mayPlace(stack)) {
                continue;
            }
            int space = slot.getMaxStackSize(stack) - target.getCount();
            if (space <= 0) {
                continue;
            }
            slot.set(PackMenus.takeInto(target, stack, Math.min(space, stack.getCount())));
            researchlib$movedPacks = true;
        }
        if (stack.isEmpty()) {
            researchlib$movedPacks = false;
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "moveItemStackTo", at = @At("RETURN"), cancellable = true)
    private void researchlib$reportPremerge(ItemStack stack, int start, int end, boolean reverse,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (researchlib$movedPacks) {
            researchlib$movedPacks = false;
            cir.setReturnValue(true);
        }
    }
}
