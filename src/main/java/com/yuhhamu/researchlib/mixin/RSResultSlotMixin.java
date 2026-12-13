package com.yuhhamu.researchlib.mixin;

import com.refinedmods.refinedstorage.api.network.grid.IGrid;
import com.refinedmods.refinedstorage.container.slot.grid.ResultCraftingGridSlot;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.refinedstorage.RSGridRecipe;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ResultCraftingGridSlot.class, remap = false)
public abstract class RSResultSlotMixin extends ResultSlot {

    @Shadow
    @Final
    private IGrid grid;

    private RSResultSlotMixin(Player player, CraftingContainer craftSlots, Container container, int slot, int x, int y) {
        super(player, craftSlots, container, slot, x, y);
    }

    @Override
    public boolean mayPickup(Player player) {
        if (grid instanceof RSGridRecipe gridRecipe) {
            CraftingRecipe recipe = gridRecipe.researchlib$currentRecipe();
            if (recipe != null && GenericCraftGate.isLockedForPlayer(player, recipe.getId())) {
                return false;
            }
        }
        return super.mayPickup(player);
    }
}
