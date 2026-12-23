package com.yuhhamu.researchlib.mixin;

import com.enderio.machines.common.io.item.MachineInventory;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the capacitor slot: a locked capacitor may still be stored or crafted with in other slots. */
@Mixin(value = MachineInventory.class, remap = false)
public abstract class EnderIOCapacitorSlotMixin {

    @Inject(method = "isItemValid", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedCapacitor(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        MachineInventory inventory = (MachineInventory) (Object) this;
        if (cir.getReturnValueZ() && inventory.getLayout().supportsCapacitor()
                && slot == inventory.getLayout().getCapacitorSlot() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
