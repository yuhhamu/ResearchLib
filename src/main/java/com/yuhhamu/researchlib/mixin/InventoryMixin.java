package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.pack.PackMenus;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * §85: picking up packs (and anything else that goes through {@code Inventory#add}) tops up a
 * partly-used stack of the same pack instead of opening a new slot - see
 * {@code AbstractContainerMenuMixin} for why vanilla never would. Same slot order as vanilla's
 * {@code getSlotWithRemainingSpace}: selected hotbar slot, offhand, then the main inventory.
 */
@Mixin(Inventory.class)
public abstract class InventoryMixin {

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void researchlib$premergePacks(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != -1 || stack.isEmpty()) {
            return;
        }
        Inventory inventory = (Inventory) (Object) this;
        int mainSize = inventory.items.size();
        for (int k = -2; k < mainSize && !stack.isEmpty(); k++) {
            int index = k == -2 ? inventory.selected : k == -1 ? 40 /* offhand */ : k;
            if (k >= 0 && k == inventory.selected) {
                continue;
            }
            ItemStack target = inventory.getItem(index);
            if (!PackMenus.canWearMerge(stack, target)) {
                continue;
            }
            int space = Math.min(target.getMaxStackSize(), inventory.getMaxStackSize()) - target.getCount();
            if (space <= 0) {
                continue;
            }
            ItemStack result = PackMenus.takeInto(target, stack, Math.min(space, stack.getCount()));
            result.setPopTime(5);
            inventory.setItem(index, result);
        }
        if (stack.isEmpty()) {
            cir.setReturnValue(true);
        }
    }
}
