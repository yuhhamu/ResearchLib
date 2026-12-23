package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.yuhhamu.researchlib.core.compat.cei.CeiEnchantingLock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The classic Blaze Enchanter refuses what the placer may not enchant yet. */
@Pseudo
@Mixin(targets = "plus.dragons.createenchantmentindustry.common.processing.classic_enchanter.ClassicEnchanterBehaviour", remap = false)
public abstract class CeiClassicEnchanterMixin {

    @Inject(method = "canProcess", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateEnchanting(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (CeiEnchantingLock.blocksEnchanting(((BlockEntityBehaviour) (Object) this).blockEntity, stack)) {
            cir.setReturnValue(false);
        }
    }
}
