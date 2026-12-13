package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity", remap = false)
public abstract class FarmersDelightCuttingBoardMixin {

    @Shadow
    private ResourceLocation lastRecipeID;

    @Inject(method = "getMatchingRecipe(Lnet/minecraftforge/items/wrapper/RecipeWrapper;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Ljava/util/Optional;",
            at = @At("HEAD"))
    private void researchlib$forgetLockedRecipe(RecipeWrapper inventory, ItemStack tool, Player player,
                                                CallbackInfoReturnable<Optional<?>> cir) {
        if (lastRecipeID != null && (GenericCraftGate.isLockedNow(lastRecipeID)
                || (player != null && GenericCraftGate.isLockedForPlayer(player, lastRecipeID)))) {
            lastRecipeID = null;
        }
    }
}
