package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.rechiseled.RechiseledGate;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every conversion of the chisel menu ends in one of two writes: the chiselled stack
 * ({@code setCurrentEntry}, {@code toggleConnecting}) or an inventory slot ({@code chiselAll}).
 * Gating the writes keeps this independent of how the target is chosen.
 *
 * <p>{@code m_6836_} is the SRG name of {@code Inventory#setItem}.</p>
 */
@Pseudo
@Mixin(targets = "com.supermartijn642.rechiseled.screen.BaseChiselingContainer", remap = false)
public abstract class RechiseledChiselingMixin {

    @Unique
    private Player researchlib$player;

    @Shadow(remap = false)
    public abstract void setCurrentStack(ItemStack stack);

    @Inject(method = "addSlots(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"))
    private void researchlib$rememberPlayer(Player player, CallbackInfo ci) {
        researchlib$player = player;
    }

    @Redirect(method = {"setCurrentEntry", "toggleConnecting"}, at = @At(value = "INVOKE",
            target = "Lcom/supermartijn642/rechiseled/screen/BaseChiselingContainer;setCurrentStack(Lnet/minecraft/world/item/ItemStack;)V"))
    private void researchlib$convertHeld(@Coerce Object self, ItemStack result) {
        if (!RechiseledGate.isTargetLocked(researchlib$player, result)) {
            setCurrentStack(result);
        }
    }

    @Redirect(method = "chiselAll", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;m_6836_(ILnet/minecraft/world/item/ItemStack;)V"))
    private void researchlib$convertSlot(Inventory inventory, int slot, ItemStack result) {
        if (!RechiseledGate.isTargetLocked(inventory.player, result)) {
            inventory.setItem(slot, result);
        }
    }
}
