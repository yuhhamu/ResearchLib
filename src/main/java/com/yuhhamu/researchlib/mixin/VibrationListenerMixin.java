package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.SneakSilenceGate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** §90: marks "a vibration listener (sculk sensor / shrieker / warden) is judging an event" so
 * {@code EntitySteppingMixin} only changes sneaking's meaning there. */
@Mixin(VibrationSystem.Listener.class)
public abstract class VibrationListenerMixin {

    @Inject(method = "handleGameEvent", at = @At("HEAD"))
    private void researchlib$enter(ServerLevel level, GameEvent event, GameEvent.Context context, Vec3 pos,
                                   CallbackInfoReturnable<Boolean> cir) {
        SneakSilenceGate.enter();
    }

    @Inject(method = "handleGameEvent", at = @At("RETURN"))
    private void researchlib$exit(ServerLevel level, GameEvent event, GameEvent.Context context, Vec3 pos,
                                  CallbackInfoReturnable<Boolean> cir) {
        SneakSilenceGate.exit();
    }
}
