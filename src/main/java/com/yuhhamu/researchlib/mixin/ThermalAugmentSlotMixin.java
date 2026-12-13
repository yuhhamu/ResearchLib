package com.yuhhamu.researchlib.mixin;

import cofh.thermal.lib.common.block.entity.AugmentableBlockEntity;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

@Mixin(value = AugmentableBlockEntity.class, remap = false)
public abstract class ThermalAugmentSlotMixin {

    @ModifyArg(method = "addAugmentSlots",
            at = @At(value = "INVOKE", target = "Lcofh/lib/common/inventory/ItemStorageCoFH;<init>(ILjava/util/function/Predicate;)V"),
            index = 1)
    private Predicate<ItemStack> researchlib$refuseLockedAugments(Predicate<ItemStack> validator) {
        BlockEntity machine = (BlockEntity) (Object) this;
        return validator.and(stack -> !InstallLock.isLocked(stack, machine));
    }
}
