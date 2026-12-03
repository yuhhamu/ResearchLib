package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** §90: a piglin will not pick up gold thrown by a player who has not researched bartering
 * (the thrower is recorded by {@code VanillaActionLocks#onToss}). Handing it over directly is
 * stopped by the EntityInteract handler. */
@Mixin(PiglinAi.class)
public abstract class PiglinAiMixin {

    @Inject(method = "pickUpItem", at = @At("HEAD"), cancellable = true)
    private static void researchlib$gateBartering(Piglin piglin, ItemEntity item, CallbackInfo ci) {
        if (!item.getPersistentData().hasUUID(VanillaActionLocks.THROWER_KEY)
                || !(piglin.level() instanceof ServerLevel level)) {
            return;
        }
        if (VanillaActionLocks.lockedFor(level, item.getPersistentData().getUUID(VanillaActionLocks.THROWER_KEY),
                VanillaActionLocks.PIGLIN_BARTERING)) {
            ci.cancel();
        }
    }
}
