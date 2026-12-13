package com.yuhhamu.researchlib.mixin;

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
        return installSlot && InstallLock.isLocked(stack, researchlib$machine());
    }

    private BlockEntity researchlib$machine() {
        if (listener instanceof BlockEntity machine) {
            return machine;
        }
        return listener instanceof MekanismUpgradeComponentAccessor component ? component.researchlib$getTile() : null;
    }
}
