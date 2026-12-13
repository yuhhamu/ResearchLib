package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.common.content.qio.QIOCraftingWindow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = QIOCraftingWindow.class, remap = false)
public abstract class MekanismQIOCraftingMixin {

    @Shadow
    private CraftingRecipe lastRecipe;

    @Inject(method = "updateOutputSlot(Lnet/minecraft/world/level/Level;)V", at = @At("HEAD"))
    private void researchlib$forgetLockedRecipe(Level level, CallbackInfo ci) {
        if (lastRecipe != null && GenericCraftGate.isLocked(lastRecipe)) {
            lastRecipe = null;
        }
    }

    @Inject(method = "validateAndUnlockRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)Z",
            at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedCraft(Level level, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (lastRecipe != null && GenericCraftGate.isLockedForPlayer(player, lastRecipe.getId())) {
            cir.setReturnValue(false);
        }
    }
}
