package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swapping a filled upgrade slot can skip {@code UpgradeData#canAddUpgrade}. */
@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.inventory.InventoryUpgrade", remap = false)
public abstract class StorageDrawersUpgradeSwapMixin {

    @Inject(method = "canSwapUpgrade", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
