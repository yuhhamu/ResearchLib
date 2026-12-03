package com.yuhhamu.researchlib.mixin;

import appeng.items.tools.powered.EntropyManipulatorItem;
import appeng.recipes.entropy.EntropyMode;
import appeng.recipes.entropy.EntropyRecipe;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** §98 (2026-12-04): the Entropy Manipulator's recipes and in-world smelting use its user's research. */
@Mixin(value = EntropyManipulatorItem.class, remap = false)
public abstract class AE2EntropyManipulatorMixin {

    @Inject(method = "tryApplyEffect", at = @At("HEAD"))
    private void researchlib$enter(Level level, ItemStack item, BlockPos pos, Direction side, Player player, boolean tryBoth,
                                   CallbackInfoReturnable<Boolean> cir) {
        AE2Machines.enterEntropy(player);
    }

    @Inject(method = "tryApplyEffect", at = @At("RETURN"))
    private void researchlib$exit(Level level, ItemStack item, BlockPos pos, Direction side, Player player, boolean tryBoth,
                                  CallbackInfoReturnable<Boolean> cir) {
        AE2Machines.exitEntropy();
    }

    @Inject(method = "findRecipe", at = @At("RETURN"), cancellable = true)
    private static void researchlib$gateRecipe(Level level, EntropyMode mode, BlockState blockState, FluidState fluidState,
                                               CallbackInfoReturnable<EntropyRecipe> cir) {
        EntropyRecipe recipe = cir.getReturnValue();
        if (recipe != null && AE2Machines.isEntropyLocked(level, recipe.getId())) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "performInWorldSmelting", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateSmelting(ItemStack item, Level level, Player player, BlockPos pos, Block block,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (AE2Machines.isInWorldSmeltingLocked(item, level, player, pos)) {
            cir.setReturnValue(false);
        }
    }
}
