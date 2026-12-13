package com.yuhhamu.researchlib.mixin;

import com.refinedmods.refinedstorage.api.autocrafting.ICraftingPattern;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.storage.disk.IStorageDisk;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.CraftingPattern;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.CraftingNode;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.Node;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.NodeList;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.NodeListener;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftingNode.class, remap = false)
public abstract class RSCraftingNodeMixin {

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void researchlib$waitForResearch(INetwork network, int ticks, NodeList nodes, IStorageDisk<ItemStack> internalStorage,
                                             IStorageDisk<FluidStack> internalFluidStorage, NodeListener listener, CallbackInfo ci) {
        ICraftingPattern pattern = ((Node) (Object) this).getPattern();
        if (pattern instanceof CraftingPattern craftingPattern && !craftingPattern.isProcessing()) {
            CraftingRecipe recipe = ((RSCraftingPatternAccessor) craftingPattern).researchlib$recipe();
            if (recipe != null && GenericCraftGate.isLocked(recipe)) {
                GenericCraftGate.noteHidden();
                ci.cancel();
            }
        }
    }
}
