package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A conversion item raises an installed stack upgrade in place; the result is checked by the slot itself. */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeConversionItem", remap = false)
public abstract class SophStackConversionMixin {

    @Inject(method = "canConvert", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedConversion(ItemStack installed, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(new ItemStack((Item) (Object) this), null)) {
            cir.setReturnValue(false);
        }
    }
}
