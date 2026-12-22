package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Apotheosis infusion recipes are read with getAllRecipesFor, which the generic gate does not filter. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.ench.table.EnchantingRecipe", remap = false)
public abstract class ApothInfusionRecipeMixin {

    @Inject(method = "matches(Lnet/minecraft/world/item/ItemStack;FFF)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GenericCraftGate.isLocked((Recipe<?>) (Object) this)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
