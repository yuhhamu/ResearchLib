package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dimensional mineshaft. */
@Pseudo
@Mixin(targets = "com.klikli_dev.occultism.common.blockentity.DimensionalMineshaftBlockEntity", remap = false)
public abstract class OccultismMineshaftMixin {

    @Shadow(remap = false)
    protected List<?> possibleResults;

    @Unique
    private int researchlib$epoch = RecipeLockEpoch.get();

    /** The mineshaft caches its (already filtered) results; drop them when research changes. */
    @Inject(method = "mine", at = @At("HEAD"))
    private void researchlib$refresh(CallbackInfo ci) {
        int now = RecipeLockEpoch.get();
        if (now != researchlib$epoch) {
            researchlib$epoch = now;
            possibleResults = null;
        }
    }
}
