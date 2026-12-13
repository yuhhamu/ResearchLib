package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.extendedcrafting.ECWrappedRecipeId;

import com.blakebr0.extendedcrafting.api.crafting.ITableRecipe;
import com.blakebr0.extendedcrafting.tileentity.AutoTableTileEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AutoTableTileEntity.WrappedRecipe.class, remap = false)
public abstract class ECWrappedRecipeMixin implements ECWrappedRecipeId {

    @Unique
    private ResourceLocation researchlib$recipeId;

    @Inject(method = "<init>(Lnet/minecraft/world/item/crafting/CraftingRecipe;Lnet/minecraft/world/inventory/CraftingContainer;)V",
            at = @At("RETURN"))
    private void researchlib$rememberCrafting(CraftingRecipe recipe, CraftingContainer container, CallbackInfo ci) {
        researchlib$recipeId = recipe.getId();
    }

    @Inject(method = "<init>(Lcom/blakebr0/extendedcrafting/api/crafting/ITableRecipe;)V", at = @At("RETURN"))
    private void researchlib$rememberTable(ITableRecipe recipe, CallbackInfo ci) {
        researchlib$recipeId = recipe.getId();
    }

    @Override
    public ResourceLocation researchlib$recipeId() {
        return researchlib$recipeId;
    }
}
