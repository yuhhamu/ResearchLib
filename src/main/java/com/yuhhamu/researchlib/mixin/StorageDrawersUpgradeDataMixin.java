package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The screen, a right-click on the drawer and the add-upgrade crafting recipe all ask this. */
@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.block.tile.tiledata.UpgradeData", remap = false)
public abstract class StorageDrawersUpgradeDataMixin {

    @Inject(method = "canAddUpgrade", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, null)) {
            cir.setReturnValue(false);
        }
    }
}
