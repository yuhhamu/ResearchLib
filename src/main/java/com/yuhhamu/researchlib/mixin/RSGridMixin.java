package com.yuhhamu.researchlib.mixin;

import com.refinedmods.refinedstorage.api.util.IStackList;
import com.refinedmods.refinedstorage.apiimpl.network.node.GridNetworkNode;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.refinedstorage.RSGridRecipe;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GridNetworkNode.class, remap = false)
public abstract class RSGridMixin implements RSGridRecipe {

    @Shadow
    private CraftingRecipe currentRecipe;

    @Override
    public CraftingRecipe researchlib$currentRecipe() {
        return currentRecipe;
    }

    @Inject(method = "onCrafted", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLocked(Player player, IStackList<ItemStack> availableItems, IStackList<ItemStack> usedItems,
                                          CallbackInfo ci) {
        if (currentRecipe != null && GenericCraftGate.isLockedForPlayer(player, currentRecipe.getId())) {
            ci.cancel();
        }
    }

    @Inject(method = "onCraftedShift", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedShift(Player player, CallbackInfo ci) {
        if (currentRecipe != null && GenericCraftGate.isLockedForPlayer(player, currentRecipe.getId())) {
            ci.cancel();
        }
    }
}
