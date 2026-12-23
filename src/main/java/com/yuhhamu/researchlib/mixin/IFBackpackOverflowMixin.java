package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.worlddata.BackpackDataManager;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A tier cap can leave a slot holding more than its limit, and inserting would cut it down to the limit. */
@Mixin(value = BackpackDataManager.BackpackItemHandler.class, remap = false)
public abstract class IFBackpackOverflowMixin {

    @Shadow
    private int maxAmount;

    @Shadow
    public abstract boolean isItemValid(int slot, ItemStack stack);

    @Shadow
    public abstract BackpackDataManager.SlotDefinition getSlotDefinition(int slot);

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void researchlib$keepOverflow(int slot, ItemStack stack, boolean simulate,
                                          CallbackInfoReturnable<ItemStack> cir) {
        if (isItemValid(slot, stack) && getSlotDefinition(slot).getAmount() > maxAmount) {
            cir.setReturnValue(getSlotDefinition(slot).isVoidItems() ? ItemStack.EMPTY : stack);
        }
    }
}
