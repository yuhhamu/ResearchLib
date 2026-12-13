package com.yuhhamu.researchlib.mixin;

import appeng.api.inventories.InternalInventory;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "appeng.api.upgrades.UpgradeInventory$UpgradeInvFilter", remap = false)
public abstract class AE2UpgradeFilterMixin {

    @Inject(method = "allowInsert", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedCard(InternalInventory inventory, int slot, ItemStack stack,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
