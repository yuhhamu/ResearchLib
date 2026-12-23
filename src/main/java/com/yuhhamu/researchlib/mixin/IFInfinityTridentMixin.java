package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.item.infinity.item.ItemInfinityTrident;
import com.yuhhamu.researchlib.core.compat.industrialforegoing.InfinityTierCap;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The chosen enchantment levels are stored on the stack and may be above what the capped tier allows. */
@Mixin(value = ItemInfinityTrident.class, remap = false)
public abstract class IFInfinityTridentMixin {

    @Shadow
    public abstract int getMaxLoyalty(ItemStack stack);

    @Shadow
    public abstract int getMaxRiptide(ItemStack stack);

    @Shadow
    public abstract boolean canChanneling(ItemStack stack);

    @Inject(method = "getCurrentLoyalty", at = @At("RETURN"), cancellable = true)
    private void researchlib$capLoyalty(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (InfinityTierCap.isCapped(stack)) {
            cir.setReturnValue(Math.min(cir.getReturnValueI(), getMaxLoyalty(stack)));
        }
    }

    @Inject(method = "getCurrentRiptide", at = @At("RETURN"), cancellable = true)
    private void researchlib$capRiptide(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (InfinityTierCap.isCapped(stack)) {
            cir.setReturnValue(Math.min(cir.getReturnValueI(), getMaxRiptide(stack)));
        }
    }

    @Inject(method = "getCurrentChanneling", at = @At("RETURN"), cancellable = true)
    private void researchlib$capChanneling(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (InfinityTierCap.isCapped(stack) && !canChanneling(stack)) {
            cir.setReturnValue(false);
        }
    }
}
