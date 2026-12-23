package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.fluxnetworks.FluxLocks;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sonar.fluxnetworks.api.network.SecurityLevel;
import sonar.fluxnetworks.common.connection.FluxNetwork;

/** {@code fluxnetworks:create_network}: a null result is what the GUI already handles as a refusal. */
@Pseudo
@Mixin(targets = "sonar.fluxnetworks.common.connection.FluxNetworkData", remap = false)
public abstract class FluxNetworksCreateMixin {

    @Inject(method = "createNetwork", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseCreate(Player creator, String name, int color, SecurityLevel security,
                                          String password, CallbackInfoReturnable<FluxNetwork> cir) {
        if (ModActionLock.deny(creator, FluxLocks.CREATE_NETWORK)) {
            cir.setReturnValue(null);
        }
    }
}
