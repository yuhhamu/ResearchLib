package com.yuhhamu.researchlib.mixin;

import com.refinedmods.refinedstorage.inventory.item.BaseItemHandler;
import com.refinedmods.refinedstorage.inventory.item.UpgradeItemHandler;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = UpgradeItemHandler.class, remap = false)
public abstract class RSUpgradeHandlerMixin extends BaseItemHandler {

    private RSUpgradeHandlerMixin(int size) {
        super(size);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !InstallLock.isLocked(stack, null) && super.isItemValid(slot, stack);
    }
}
