package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The drawers keep their upgrades in Titanium inventories; the screen, a right-click and the downgrade
 * swap all ask {@code isItemValid}. Other mods' Titanium slots are left alone.
 */
@Pseudo
@Mixin(targets = "com.hrznstudio.titanium.component.inventory.InventoryComponent", remap = false)
public abstract class FunctionalStorageUpgradeSlotMixin {

    @Shadow(remap = false)
    private com.hrznstudio.titanium.component.IComponentHarness componentHarness;

    @Inject(method = "isItemValid", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || stack.isEmpty()) {
            return;
        }
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null && "functionalstorage".equals(id.getNamespace())
                && InstallLock.isLocked(stack, (Object) componentHarness instanceof BlockEntity machine ? machine : null)) {
            cir.setReturnValue(false);
        }
    }
}
