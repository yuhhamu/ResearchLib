package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.extendedae.ExtendedAEBlockable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ExtendedAE marks a search that found nothing as stuck until the inventory changes. A search that
 * only failed because of a lock stays unstuck, so the machine starts by itself after the research.
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.util.recipe.RecipeSearchContext", remap = false)
public abstract class ExtendedAERecipeSearchMixin implements ExtendedAEBlockable {

    @Shadow(remap = false)
    public boolean stuck;

    @Unique
    private boolean researchlib$blocked;

    @Override
    public void researchlib$block() {
        researchlib$blocked = true;
    }

    @Inject(method = "findRecipe", at = @At("HEAD"))
    private void researchlib$reset(CallbackInfo ci) {
        researchlib$blocked = false;
    }

    @Inject(method = "findRecipe", at = @At("RETURN"))
    private void researchlib$keepSearching(CallbackInfo ci) {
        if (researchlib$blocked) {
            stuck = false;
        }
    }
}
