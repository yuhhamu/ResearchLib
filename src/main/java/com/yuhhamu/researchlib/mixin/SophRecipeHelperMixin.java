package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.sophisticated.SophCompacting;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

@Mixin(value = RecipeHelper.class, remap = false)
public abstract class SophRecipeHelperMixin {

    @Inject(method = "getFromCache", at = @At("HEAD"))
    private static void researchlib$fillUnfiltered(Function<?, ?> getter, Object defaultValue, CallbackInfoReturnable<Object> cir) {
        GenericCraftGate.suspend();
    }

    @Inject(method = "getFromCache", at = @At("RETURN"))
    private static void researchlib$endFill(Function<?, ?> getter, Object defaultValue, CallbackInfoReturnable<Object> cir) {
        GenericCraftGate.resume();
    }

    @Inject(method = "cacheAndGetCompactingResult(Lnet/p3pp3rf1y/sophisticatedcore/util/RecipeHelper$CompactedItem;"
            + "Lnet/minecraft/world/item/crafting/CraftingRecipe;Lnet/minecraft/world/inventory/CraftingContainer;"
            + "Lnet/minecraft/world/item/ItemStack;)Lnet/p3pp3rf1y/sophisticatedcore/util/RecipeHelper$CompactingResult;",
            at = @At("RETURN"))
    private static void researchlib$recordRecipe(@Coerce Object compactedItem, CraftingRecipe recipe, CraftingContainer inventory,
                                                 ItemStack result, CallbackInfoReturnable<RecipeHelper.CompactingResult> cir) {
        SophCompacting.record(cir.getReturnValue(), recipe.getId());
    }
}
