package com.yuhhamu.researchlib.mixin;

import blusunrize.immersiveengineering.common.gui.IESlot;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

@Mixin(IESlot.Upgrades.class)
public abstract class IEUpgradeSlotMixin {

    @Shadow(remap = false)
    @Final
    private Supplier<Player> getPlayer;

    @Inject(method = "mayPlace", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLockedFor(getPlayer.get(), stack)) {
            cir.setReturnValue(false);
        }
    }
}
