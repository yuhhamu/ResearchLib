package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity", remap = false)
public abstract class FarmersDelightCookingPotMixin {

    @Shadow
    private ResourceLocation lastRecipeID;

    @Shadow
    private boolean checkNewRecipe;

    @Inject(method = "getMatchingRecipe(Lnet/minecraftforge/items/wrapper/RecipeWrapper;)Ljava/util/Optional;", at = @At("HEAD"))
    private void researchlib$forgetLockedRecipe(RecipeWrapper inventory, CallbackInfoReturnable<Optional<?>> cir) {
        if (lastRecipeID != null && GenericCraftGate.isLockedForMachine((BlockEntity) (Object) this, lastRecipeID)) {
            lastRecipeID = null;
            checkNewRecipe = true;
        }
        GenericCraftGate.startWatching();
    }

    @Inject(method = "getMatchingRecipe(Lnet/minecraftforge/items/wrapper/RecipeWrapper;)Ljava/util/Optional;", at = @At("RETURN"))
    private void researchlib$retryWhileLocked(RecipeWrapper inventory, CallbackInfoReturnable<Optional<?>> cir) {
        if (GenericCraftGate.stopWatching() && cir.getReturnValue().isEmpty()) {
            checkNewRecipe = true;
        }
    }
}
