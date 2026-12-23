package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.StorageLockHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A drawer placed with a key in the off hand gets the key applied, without any use of the key item. */
@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.block.BlockDrawers", remap = false)
public abstract class StorageDrawersPlacementKeyMixin {

    @Redirect(method = {"setPlacedBy", "m_6402_"},
            at = @At(value = "INVOKE",
                    target = "Lcom/jaquadro/minecraft/storagedrawers/item/ItemKey;isEnabled()Z"))
    private boolean researchlib$skipLockedKey(@Coerce Item key, Level level, BlockPos pos, BlockState state,
                                              LivingEntity placer, ItemStack stack) {
        return ((StorageDrawersKeyAccessor) key).researchlib$isEnabled()
                && !StorageLockHandler.refuseKey(placer, key);
    }
}
