package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.alloying.AlloyRecipe;
import slimeknights.tconstruct.smeltery.block.entity.module.alloying.MultiAlloyingModule;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = MultiAlloyingModule.class, remap = false)
public abstract class TinkersMultiAlloyingMixin {

    @Shadow
    private List<AlloyRecipe> lastRecipes;

    @Unique
    private boolean researchlib$partial;

    @Unique
    private boolean researchlib$watching;

    @Inject(method = "iterateRecipes", at = @At("HEAD"))
    private void researchlib$dropLocked(Predicate<AlloyRecipe> action, CallbackInfoReturnable<Boolean> cir) {
        if (lastRecipes != null) {
            for (AlloyRecipe recipe : lastRecipes) {
                if (GenericCraftGate.isLocked(recipe)) {
                    lastRecipes = null;
                    break;
                }
            }
        }
    }

    @Inject(method = "getRecipes", at = @At("HEAD"))
    private void researchlib$watch(CallbackInfoReturnable<List<AlloyRecipe>> cir) {
        researchlib$watching = lastRecipes == null;
        if (researchlib$watching) {
            GenericCraftGate.startWatching();
        }
    }

    @Inject(method = "getRecipes", at = @At("RETURN"))
    private void researchlib$rememberPartial(CallbackInfoReturnable<List<AlloyRecipe>> cir) {
        if (researchlib$watching && GenericCraftGate.stopWatching()) {
            researchlib$partial = true;
        }
        researchlib$watching = false;
    }

    @Inject(method = "iterateRecipes", at = @At("RETURN"))
    private void researchlib$retryPartial(Predicate<AlloyRecipe> action, CallbackInfoReturnable<Boolean> cir) {
        if (researchlib$partial) {
            researchlib$partial = false;
            lastRecipes = null;
        }
    }
}
