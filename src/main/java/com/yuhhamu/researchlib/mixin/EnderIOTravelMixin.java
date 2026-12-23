package com.yuhhamu.researchlib.mixin;

import com.enderio.api.travel.ITravelTarget;
import com.enderio.base.common.handler.TravelHandler;
import com.yuhhamu.researchlib.core.compat.enderio.EnderIOActions;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every staff and Travel Anchor move ends in one of these two on the server (anchor and elevator moves arrive
 * through {@code RequestTravelPacket}); the client never moves the player itself.
 */
@Mixin(value = TravelHandler.class, remap = false)
public abstract class EnderIOTravelMixin {

    @Inject(method = "shortTeleport", at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseBlink(Level level, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (ModActionLock.deny(player, EnderIOActions.WARP)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "blockTeleportTo", at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseAnchorTravel(Level level, Player player, ITravelTarget target,
                                                       boolean sendToServer, CallbackInfoReturnable<Boolean> cir) {
        if (ModActionLock.deny(player, EnderIOActions.WARP)) {
            cir.setReturnValue(false);
        }
    }
}
