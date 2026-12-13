package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MillstoneBlockEntity.class, remap = false)
public abstract class CreateMillstoneMixin {

    @Shadow
    private MillingRecipe lastRecipe;

    @Inject(method = {"tick()V", "process()V"}, at = @At("HEAD"))
    private void researchlib$forgetLockedRecipe(CallbackInfo ci) {
        if (lastRecipe != null && GenericCraftGate.isLockedForMachine((BlockEntity) (Object) this, lastRecipe.getId())) {
            lastRecipe = null;
        }
    }
}
