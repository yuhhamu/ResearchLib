package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.p3pp3rf1y.sophisticatedbackpacks.common.CommonEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CommonEventHandler.class, remap = false)
public abstract class SophPickupMixin {

    @Inject(method = "onItemPickup", at = @At("HEAD"))
    private void researchlib$enterPicker(EntityItemPickupEvent event, CallbackInfo ci) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GenericCraftGate.enterPlayer(player);
        } else {
            GenericCraftGate.enterNothing();
        }
    }

    @Inject(method = "onItemPickup", at = @At("RETURN"))
    private void researchlib$exitPicker(EntityItemPickupEvent event, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
