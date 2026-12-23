package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Install lock for PneumaticCraft upgrades: the machine upgrade slots, and the Charging Station's
 * upgrade screen for armor, drones and tools.
 */
@Pseudo
@Mixin(targets = {
        "me.desht.pneumaticcraft.common.block.entity.AbstractPneumaticCraftBlockEntity$UpgradeHandler",
        "me.desht.pneumaticcraft.common.inventory.handler.ChargeableItemHandler"
}, remap = false)
public abstract class PncUpgradeSlotMixin {

    @Inject(method = "isItemValid", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && InstallLock.isLocked(stack, ((PncItemHandlerAccessor) this).researchlib$te())) {
            InstallLock.notify(GenericCraftGate.actingPlayer());
            cir.setReturnValue(false);
        }
    }
}
