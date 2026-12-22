package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Apotheosis salvaging recipes are read with getAllRecipesFor (SalvagingMenu#findMatch). */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.adventure.affix.salvaging.SalvagingRecipe", remap = false)
public abstract class ApothSalvagingRecipeMixin {

    @Inject(method = "matches(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GenericCraftGate.isLocked((Recipe<?>) (Object) this)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
