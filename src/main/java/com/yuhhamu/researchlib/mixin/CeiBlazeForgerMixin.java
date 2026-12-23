package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.cei.CeiEnchantingLock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import plus.dragons.createenchantmentindustry.common.processing.forger.BlazeForgerBlockEntity;
import plus.dragons.createenchantmentindustry.common.processing.forger.BlazeForgerInventory;
import plus.dragons.createenchantmentindustry.common.processing.forger.BlazeForgerMode;

/** The Blaze Forger does not start a job the placer may not do by hand yet. */
@Pseudo
@Mixin(value = BlazeForgerBlockEntity.class, remap = false)
public abstract class CeiBlazeForgerMixin {

    @Shadow
    @Final
    protected BlazeForgerInventory inventory;

    @Shadow
    public abstract BlazeForgerMode getMode();

    @Inject(method = "startProcessing", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateForging(int time, boolean consume, CallbackInfoReturnable<Boolean> cir) {
        if (CeiEnchantingLock.blocksForging((BlockEntity) (Object) this, getMode().name(),
                inventory.getStackInSlot(0), inventory.getStackInSlot(1))) {
            cir.setReturnValue(false);
        }
    }
}
