package com.yuhhamu.researchlib.mixin;

import com.hrznstudio.titanium.block.tile.MachineTile;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MachineTile.class, remap = false)
public abstract class TitaniumAugmentMixin {

    @Inject(method = "lambda$new$0(Lnet/minecraft/world/item/ItemStack;Ljava/lang/Integer;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedAugment(ItemStack stack, Integer slot, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, (BlockEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
