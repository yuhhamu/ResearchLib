package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** §90: with a banner pattern item in the loom, choosing a pattern is refused until the research is done.
 * Plain dye patterns (no pattern item) keep working. */
@Mixin(LoomMenu.class)
public abstract class LoomMenuMixin {

    @Shadow
    @Final
    private Slot patternSlot;

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void researchlib$gatePatternItem(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer serverPlayer && patternSlot.hasItem()
                && VanillaActionLocks.locked(serverPlayer, VanillaActionLocks.BANNER_PATTERN)) {
            cir.setReturnValue(false);
        }
    }
}
