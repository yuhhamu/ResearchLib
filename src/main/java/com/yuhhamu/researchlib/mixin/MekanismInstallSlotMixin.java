package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.mekanism.MekanismModuleStages;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.content.gear.IModuleItem;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.UpgradeInventorySlot;
import mekanism.common.tile.TileEntityModificationStation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasicInventorySlot.class, remap = false)
public abstract class MekanismInstallSlotMixin {

    @Shadow
    @Final
    private IContentsListener listener;

    @Inject(method = "isItemValidForInsertion", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedInstall(ItemStack stack, AutomationType automationType,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (researchlib$lockedInstall(stack)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedInsert(ItemStack stack, Action action, AutomationType automationType,
                                                CallbackInfoReturnable<ItemStack> cir) {
        if (researchlib$lockedInstall(stack)) {
            cir.setReturnValue(stack);
        }
    }

    private boolean researchlib$lockedInstall(ItemStack stack) {
        boolean installSlot = (Object) this instanceof UpgradeInventorySlot
                || (listener instanceof TileEntityModificationStation && stack.getItem() instanceof IModuleItem);
        if (installSlot && InstallLock.isLocked(stack, researchlib$machine())) {
            return true;
        }
        return listener instanceof TileEntityModificationStation station && researchlib$lockedStage(station, stack);
    }

    /** A second or later copy of a module, whichever of the module and the gear goes in last. */
    private boolean researchlib$lockedStage(TileEntityModificationStation station, ItemStack stack) {
        if (stack.getItem() instanceof IModuleItem) {
            return MekanismModuleStages.nextStageLocked(stack, station.containerSlot.getStack(), station);
        }
        return (Object) this == station.containerSlot && MekanismModuleStages.nextStageLocked(
                ((MekanismModificationStationAccessor) station).researchlib$getModuleSlot().getStack(), stack, station);
    }

    private BlockEntity researchlib$machine() {
        if (listener instanceof BlockEntity machine) {
            return machine;
        }
        return listener instanceof MekanismUpgradeComponentAccessor component ? component.researchlib$getTile() : null;
    }
}
