package com.yuhhamu.researchlib.mixin;

import appeng.recipes.transform.TransformCircumstance;
import appeng.recipes.transform.TransformLogic;
import appeng.recipes.transform.TransformRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * §98 (2026-12-04): in-world transforms ({@code ae2:transform}, e.g. fluix crystals in water) use
 * the research of the player who threw the item. A locked recipe is skipped: its ingredient list
 * reads as empty at the {@code recipe.ingredients.size() != 0} check, which is the first read of
 * that field in the loop.
 */
@Mixin(value = TransformLogic.class, remap = false)
public abstract class AE2TransformLogicMixin {

    @Inject(method = "tryTransform", at = @At("HEAD"))
    private static void researchlib$enter(ItemEntity entity, Predicate<TransformCircumstance> circumstance,
                                          CallbackInfoReturnable<Boolean> cir) {
        AE2Machines.enterTransform(entity);
    }

    @Inject(method = "tryTransform", at = @At("RETURN"))
    private static void researchlib$exit(ItemEntity entity, Predicate<TransformCircumstance> circumstance,
                                         CallbackInfoReturnable<Boolean> cir) {
        AE2Machines.exitTransform();
    }

    @Redirect(method = "tryTransform", at = @At(value = "FIELD", ordinal = 0, opcode = org.objectweb.asm.Opcodes.GETFIELD,
            target = "Lappeng/recipes/transform/TransformRecipe;ingredients:Lnet/minecraft/core/NonNullList;"))
    private static NonNullList<Ingredient> researchlib$gateRecipe(TransformRecipe recipe) {
        return AE2Machines.isTransformLocked(recipe.getId()) ? NonNullList.create() : recipe.ingredients;
    }
}
