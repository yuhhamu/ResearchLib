package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasinOperatingBlockEntity.class, remap = false)
public abstract class CreateBasinMixin {

    @Inject(method = "matchBasinRecipe(Lnet/minecraft/world/item/crafting/Recipe;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLockedRecipe(Recipe<?> recipe, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && recipe != null && GenericCraftGate.isLocked(recipe)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
