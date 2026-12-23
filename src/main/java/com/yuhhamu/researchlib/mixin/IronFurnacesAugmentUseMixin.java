package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Right-clicking a placed furnace with an augment installs it without opening the GUI. */
@Pseudo
@Mixin(targets = "ironfurnaces.blocks.furnaces.BlockIronFurnaceBase", remap = false)
public abstract class IronFurnacesAugmentUseMixin {

    @Inject(method = "interactAugment", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedAugment(Level level, BlockPos pos, Player player, InteractionHand hand,
                                                 ItemStack copy, CallbackInfoReturnable<InteractionResult> cir) {
        if (InstallLock.isLockedFor(player, player.getItemInHand(hand))) {
            InstallLock.notify(player);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
