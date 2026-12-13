package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Inject(method = "doTick", at = @At("HEAD"))
    private void researchlib$enterTick(CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        GenericCraftGate.enterPlayerWithItem(self, self.getUseItem());
    }

    @Inject(method = "doTick", at = @At("RETURN"))
    private void researchlib$exitTick(CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
