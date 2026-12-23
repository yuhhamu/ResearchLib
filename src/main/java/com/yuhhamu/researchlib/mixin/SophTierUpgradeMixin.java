package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.StorageTierUpgradeLock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/** Every placed-block tier upgrade ends here: the item itself and the controller, which skips the item use. */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.item.StorageTierUpgradeItem", remap = false)
public abstract class SophTierUpgradeMixin {

    @Inject(method = "tryUpgradeStorage(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;"
            + "Ljava/util/function/Consumer;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedTier(ItemStack stack, Level level, BlockPos pos, BlockState state,
                                              Player player, Component name, Consumer<Component> failures,
                                              CallbackInfoReturnable<InteractionResult> cir) {
        if (StorageTierUpgradeLock.refuse(player, stack)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
