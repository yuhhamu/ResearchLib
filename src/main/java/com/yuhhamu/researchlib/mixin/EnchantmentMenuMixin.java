package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** §90: the enchanting table refuses weapons / tools / armour until their enchanting research is done. */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin {

    @Shadow
    @Final
    private Container enchantSlots;

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateEnchanting(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ResourceLocation action = VanillaActionLocks.enchantingAction(enchantSlots.getItem(0));
        if (action != null && VanillaActionLocks.locked(serverPlayer, action)) {
            cir.setReturnValue(false);
        }
    }
}
