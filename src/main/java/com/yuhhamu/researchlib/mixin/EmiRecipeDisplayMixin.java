package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.client.emi.LockedRecipeDecorator;
import dev.emi.emi.screen.RecipeDisplay;
import dev.emi.emi.screen.WidgetGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the lock marker on EMI's recipe display; see {@link LockedRecipeDecorator}. */
@Pseudo
@Mixin(value = RecipeDisplay.class, remap = false)
public abstract class EmiRecipeDisplayMixin {

    @Inject(method = "getWidgets", at = @At("RETURN"))
    private void researchlib$markLocked(int x, int y, int availableWidth, int availableHeight,
                                        CallbackInfoReturnable<WidgetGroup> cir) {
        RecipeDisplay display = (RecipeDisplay) (Object) this;
        if (display.recipe != null) {
            LockedRecipeDecorator.decorate(display.recipe, cir.getReturnValue());
        }
    }
}
