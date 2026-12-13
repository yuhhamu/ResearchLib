package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.kinetics.deployer.ManualApplicationRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ManualApplicationRecipe.class, remap = false)
public abstract class CreateManualApplicationMixin {

    @Inject(method = "manualApplicationRecipesApplyInWorld(Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickBlock;)V",
            at = @At("HEAD"))
    private static void researchlib$begin(CallbackInfo ci) {
        GenericCraftGate.beginFullListFilter();
    }

    @Inject(method = "manualApplicationRecipesApplyInWorld(Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickBlock;)V",
            at = @At("RETURN"))
    private static void researchlib$end(CallbackInfo ci) {
        GenericCraftGate.endFullListFilter();
    }
}
