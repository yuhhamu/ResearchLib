package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.SneakSilenceGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** §90: while a vibration listener is judging (see {@code VibrationListenerMixin}), a sneaking player
 * who has not researched it does not count as stepping carefully - the sneak no longer hides them.
 * Everywhere else (magma blocks, turtle eggs, ...) sneaking behaves as usual. */
@Mixin(Entity.class)
public abstract class EntitySteppingMixin {

    @Inject(method = "isSteppingCarefully", at = @At("RETURN"), cancellable = true)
    private void researchlib$noSilentSneak(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && SneakSilenceGate.active()
                && (Object) this instanceof ServerPlayer player && SneakSilenceGate.locked(player)) {
            cir.setReturnValue(false);
        }
    }
}
