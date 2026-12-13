package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import mekanism.common.item.ItemUpgrade;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemUpgrade.class)
public abstract class MekanismUpgradeItemMixin {

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedInstall(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (InstallLock.isLockedFor(context.getPlayer(), context.getItemInHand())) {
            InstallLock.notify(context.getPlayer());
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
