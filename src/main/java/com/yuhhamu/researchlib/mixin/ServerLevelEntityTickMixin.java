package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelEntityTickMixin {

    @Inject(method = "tickNonPassenger", at = @At("HEAD"))
    private void researchlib$enterEntity(Entity entity, CallbackInfo ci) {
        GenericCraftGate.enterEntity(entity);
    }

    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void researchlib$exitEntity(Entity entity, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
