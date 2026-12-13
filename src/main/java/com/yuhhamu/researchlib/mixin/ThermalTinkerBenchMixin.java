package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cofh.thermal.core.common.inventory.TinkerBenchMenu$1", remap = false)
public abstract class ThermalTinkerBenchMixin {

    @Inject(method = "m_7013_", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedAugment(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
