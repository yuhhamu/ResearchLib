package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SequencedAssemblyRecipe.class, remap = false)
public abstract class CreateSequencedAssemblyMixin {

    @Inject(method = {"getRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/Optional;",
            "getRecipes(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/stream/Stream;"},
            at = @At("HEAD"))
    private static void researchlib$begin(CallbackInfoReturnable<?> cir) {
        GenericCraftGate.beginFullListFilter();
    }

    @Inject(method = {"getRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/Optional;",
            "getRecipes(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/stream/Stream;"},
            at = @At("RETURN"))
    private static void researchlib$end(CallbackInfoReturnable<?> cir) {
        GenericCraftGate.endFullListFilter();
    }
}
