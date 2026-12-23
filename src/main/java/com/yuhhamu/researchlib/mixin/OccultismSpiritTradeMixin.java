package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Trader spirits keep a recipe by id (byKey), which the generic gate does not see. */
@Pseudo
@Mixin(targets = "com.klikli_dev.occultism.crafting.recipe.SpiritTradeRecipe", remap = false)
public abstract class OccultismSpiritTradeMixin {

    @Inject(method = "isValid(Ljava/util/List;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GenericCraftGate.isLocked((Recipe<?>) (Object) this)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
