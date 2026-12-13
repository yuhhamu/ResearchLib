package com.yuhhamu.researchlib.mixin;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import cofh.thermal.lib.util.recipes.internal.IMachineRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalRecipeIds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MachineBlockEntity.class, remap = false)
public abstract class ThermalMachineMixin {

    @Shadow
    protected IMachineRecipe curRecipe;

    @Inject(method = "canProcessStart()Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && ThermalRecipeIds.isLockedNow(curRecipe)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
