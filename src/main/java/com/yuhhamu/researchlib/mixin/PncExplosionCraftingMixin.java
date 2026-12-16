package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import me.desht.pneumaticcraft.common.event.MiscEventHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.level.ExplosionEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MiscEventHandler.class, remap = false)
public abstract class PncExplosionCraftingMixin {

    @Unique
    private boolean researchlib$entered;

    @Inject(method = "explosionCraftingEvent", at = @At("HEAD"))
    private void researchlib$enter(ExplosionEvent.Detonate event, CallbackInfo ci) {
        researchlib$entered = event.getLevel() instanceof ServerLevel;
        if (event.getLevel() instanceof ServerLevel level) {
            GenericCraftGate.enterActor(level, "pneumaticcraft", event.getExplosion().getIndirectSourceEntity());
        }
    }

    @Inject(method = "explosionCraftingEvent", at = @At("RETURN"))
    private void researchlib$exit(ExplosionEvent.Detonate event, CallbackInfo ci) {
        if (researchlib$entered) {
            researchlib$entered = false;
            GenericCraftGate.exit();
        }
    }
}
