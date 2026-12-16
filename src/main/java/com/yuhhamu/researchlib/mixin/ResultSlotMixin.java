package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.CraftingGridGate;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin extends Slot {

    private ResultSlotMixin(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    @Override
    public boolean mayPickup(Player player) {
        if (this.container instanceof ResultContainer result
                && result.getRecipeUsed() instanceof CraftingRecipe recipe
                && !CraftingGridGate.allows(player, recipe)) {
            return false;
        }
        return super.mayPickup(player);
    }
}
