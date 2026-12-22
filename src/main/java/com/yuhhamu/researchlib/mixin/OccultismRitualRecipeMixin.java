package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The golden bowl looks rituals up with getAllRecipesFor; the activating player is the context. */
@Pseudo
@Mixin(targets = "com.klikli_dev.occultism.crafting.recipe.RitualRecipe", remap = false)
public abstract class OccultismRitualRecipeMixin {

    @Inject(method = "matches(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GenericCraftGate.isLocked((Recipe<?>) (Object) this)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
