package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tinkering Table: an augment is applied by placing it in one of these slots. */
@Pseudo
@Mixin(targets = "com.blakebr0.mysticalagriculture.container.slot.AugmentSlot", remap = false)
public abstract class MysticalAugmentSlotMixin {

    @Inject(method = {"mayPlace", "m_5857_"}, at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedAugment(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
