package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.item.infinity.InfinityTier;
import com.buuz135.industrial.item.infinity.ItemInfinity;
import com.yuhhamu.researchlib.core.compat.industrialforegoing.InfinityTierCap;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every tier lookup of an Infinity tool starts from one of these two. */
@Mixin(value = ItemInfinity.class, remap = false)
public abstract class IFInfinityTierMixin {

    @Inject(method = "getPowerFromStack", at = @At("RETURN"), cancellable = true)
    private static void researchlib$capPower(ItemStack stack, CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(InfinityTierCap.power(stack, cir.getReturnValueJ()));
    }

    @Inject(method = "getSelectedTier", at = @At("RETURN"), cancellable = true)
    private static void researchlib$capSelectedTier(ItemStack stack, CallbackInfoReturnable<InfinityTier> cir) {
        cir.setReturnValue(InfinityTierCap.tier(stack, cir.getReturnValue()));
    }
}
