package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmokingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The demonic partner cooks smoking recipes it finds with getAllRecipesFor. */
@Pseudo
@Mixin(targets = "com.klikli_dev.occultism.common.entity.spirit.demonicpartner.DemonicPartner", remap = false)
public abstract class OccultismDemonicPartnerMixin {

    @Inject(method = "getRecipe", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(ItemStack stack, CallbackInfoReturnable<Optional<SmokingRecipe>> cir) {
        Optional<SmokingRecipe> recipe = cir.getReturnValue();
        if (recipe.isPresent() && GenericCraftGate.isLocked(recipe.get())) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
