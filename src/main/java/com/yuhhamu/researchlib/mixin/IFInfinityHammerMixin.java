package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.item.infinity.item.ItemInfinityHammer;
import com.yuhhamu.researchlib.core.compat.industrialforegoing.InfinityTierCap;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The chosen beheading level is stored on the stack and may be above what the capped tier allows. */
@Mixin(value = ItemInfinityHammer.class, remap = false)
public abstract class IFInfinityHammerMixin {

    @Shadow
    public abstract int getMaxBeheading(ItemStack stack);

    @Inject(method = "getCurrentBeheading", at = @At("RETURN"), cancellable = true)
    private void researchlib$cap(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (InfinityTierCap.isCapped(stack)) {
            cir.setReturnValue(Math.min(cir.getReturnValueI(), getMaxBeheading(stack)));
        }
    }
}
