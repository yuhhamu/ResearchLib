package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.fluxnetworks.FluxLocks;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sonar.fluxnetworks.common.device.TileFluxController;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code fluxnetworks:wireless_charging}: the controller rebuilds the list of players to charge every few
 * seconds, so locked ones are taken out of it there. That also stops charging that was already on.
 */
@Pseudo
@Mixin(targets = "sonar.fluxnetworks.common.device.FluxControllerHandler", remap = false)
public abstract class FluxNetworksWirelessMixin {

    @Shadow(remap = false)
    @Final
    private Map<ServerPlayer, Object> mPlayers;

    @Shadow(remap = false)
    @Final
    TileFluxController mDevice;

    /** Players already told, so the message does not repeat every few seconds. */
    @Unique
    private final Set<UUID> researchlib$told = new HashSet<>();

    @Inject(method = "updatePlayers", at = @At("RETURN"))
    private void researchlib$dropLocked(CallbackInfo ci) {
        if (mPlayers.isEmpty()) {
            return;
        }
        boolean ownerLocked = FluxLocks.isLockedFor(mDevice, FluxLocks.WIRELESS_CHARGING);
        mPlayers.keySet().removeIf(player -> {
            if (!ownerLocked && !ModActionLock.isLocked(player, FluxLocks.WIRELESS_CHARGING)) {
                researchlib$told.remove(player.getUUID());
                return false;
            }
            if (researchlib$told.add(player.getUUID()) && !ModActionLock.deny(player, FluxLocks.WIRELESS_CHARGING)) {
                FluxLocks.notify(mDevice, player, FluxLocks.WIRELESS_CHARGING);
            }
            return true;
        });
    }
}
