package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import net.p3pp3rf1y.sophisticatedcore.upgrades.cooking.CookingLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = CookingLogic.class, remap = false)
public abstract class SophCookingEpochMixin {

    @Shadow
    private boolean cookingRecipeInitialized;

    @Unique
    private int researchlib$epoch = -1;

    @Inject(method = "getCookingRecipe()Ljava/util/Optional;", at = @At("HEAD"))
    private void researchlib$recheckOnLockChange(CallbackInfoReturnable<Optional<?>> cir) {
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch != now) {
            researchlib$epoch = now;
            cookingRecipeInitialized = false;
        }
    }
}
