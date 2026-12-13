package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.common.recipe.lookup.cache.type.BaseInputCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Predicate;

@Mixin(value = BaseInputCache.class, remap = false)
public abstract class MekanismInputTypeCacheMixin<RECIPE extends MekanismRecipe> {

    @ModifyVariable(method = "findFirstRecipe(Ljava/util/Collection;Ljava/util/function/Predicate;)Lmekanism/api/recipes/MekanismRecipe;",
            at = @At("HEAD"), argsOnly = true)
    private Predicate<RECIPE> researchlib$unlockedOnly(Predicate<RECIPE> matcher) {
        return GenericCraftGate.unlockedOnly(matcher);
    }
}
