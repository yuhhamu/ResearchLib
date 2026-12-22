package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Apotheosis enchanting table: infusion recipes (per viewing player) and the vanilla enchanting action locks. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.ench.table.ApothEnchantmentMenu", remap = false)
public abstract class ApothEnchantmentMenuMixin {

    @Shadow(remap = false)
    @Final
    protected Player player;

    @Inject(method = {"slotsChanged", "m_6199_"}, at = @At("HEAD"))
    private void researchlib$enterSlots(Container container, CallbackInfo ci) {
        researchlib$enter();
    }

    @Inject(method = {"slotsChanged", "m_6199_"}, at = @At("RETURN"))
    private void researchlib$exitSlots(Container container, CallbackInfo ci) {
        GenericCraftGate.exit();
    }

    /** The override never calls super, so the §90 enchanting action lock has to be repeated here. */
    @Inject(method = {"clickMenuButton", "m_6366_"}, at = @At("HEAD"), cancellable = true)
    private void researchlib$enterClick(Player clicker, int id, CallbackInfoReturnable<Boolean> cir) {
        if (clicker instanceof ServerPlayer serverPlayer) {
            ResourceLocation action = VanillaActionLocks.enchantingAction(((AbstractContainerMenu) (Object) this).getSlot(0).getItem());
            if (action != null && VanillaActionLocks.locked(serverPlayer, action)) {
                cir.setReturnValue(false);
                return;
            }
        }
        researchlib$enter();
    }

    @Inject(method = {"clickMenuButton", "m_6366_"}, at = @At("RETURN"))
    private void researchlib$exitClick(Player clicker, int id, CallbackInfoReturnable<Boolean> cir) {
        // A HEAD cancel returns before this injection point, so every push is matched.
        GenericCraftGate.exit();
    }

    @Unique
    private void researchlib$enter() {
        if (player instanceof ServerPlayer serverPlayer) {
            GenericCraftGate.enterPlayer(serverPlayer);
        } else {
            GenericCraftGate.enterNothing();
        }
    }
}
