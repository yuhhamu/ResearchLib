package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import owmii.powah.block.energizing.EnergizingOrbTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EnergizingOrbTile.class, remap = false)
public abstract class PowahOrbMixin {

    @Unique
    private int researchlib$epoch = -1;

    @Shadow
    private void checkRecipe() {
    }

    @Inject(method = "containRecipe", at = @At("HEAD"))
    private void researchlib$recheckOnLockChange(CallbackInfoReturnable<Boolean> cir) {
        BlockEntity self = (BlockEntity) (Object) this;
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch == now || !(self.getLevel() instanceof ServerLevel)) {
            return;
        }
        researchlib$epoch = now;
        GenericCraftGate.enterBlockEntity(self);
        try {
            checkRecipe();
        } finally {
            GenericCraftGate.exit();
        }
    }
}
