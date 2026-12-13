package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.SkilletBlockEntity", remap = false)
public abstract class FarmersDelightSkilletMixin {

    @Shadow
    private ResourceLocation lastRecipeID;

    @Inject(method = "getMatchingRecipe(Lnet/minecraft/world/Container;)Ljava/util/Optional;", at = @At("HEAD"))
    private void researchlib$forgetLockedRecipe(Container container, CallbackInfoReturnable<Optional<?>> cir) {
        if (lastRecipeID != null && GenericCraftGate.isLockedNow(lastRecipeID)) {
            lastRecipeID = null;
        }
    }
}
