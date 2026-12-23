package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.StorageTierUpgradeLock;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tier upgrades on storage carried by an entity (minecart, boat). */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.entity.StorageHolderTierUpgradeHandler", remap = false)
public abstract class SophMovingTierUpgradeMixin {

    @Inject(method = "upgrade", at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseLockedTier(Player player, @Coerce Object holder, ItemStack stack,
                                                     @Coerce Item item,
                                                     CallbackInfoReturnable<InteractionResult> cir) {
        if (StorageTierUpgradeLock.refuse(player, stack)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
