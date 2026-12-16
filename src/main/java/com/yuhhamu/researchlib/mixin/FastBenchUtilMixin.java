package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.CraftingGridGate;
import dev.shadowsoffire.fastbench.util.CraftingInventoryExt;
import dev.shadowsoffire.fastbench.util.FastBenchUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = FastBenchUtil.class, remap = false)
public abstract class FastBenchUtilMixin {

    @ModifyVariable(method = "slotChangedCraftingGrid", at = @At("STORE"), ordinal = 1)
    private static Recipe<CraftingContainer> researchlib$hideLocked(Recipe<CraftingContainer> recipe,
                                                                     Level level, Player player,
                                                                     CraftingInventoryExt inv, ResultContainer result) {
        return CraftingGridGate.allows(player, recipe) ? recipe : null;
    }
}
