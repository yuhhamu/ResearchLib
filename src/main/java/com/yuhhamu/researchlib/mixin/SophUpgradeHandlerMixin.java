package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Upgrade slots of backpacks and storage blocks: the screen, a right-click with the upgrade and every
 * subclass of the handler go through {@code isItemValid}.
 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeHandler", remap = false)
public abstract class SophUpgradeHandlerMixin {

    @Inject(method = "isItemValid", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
