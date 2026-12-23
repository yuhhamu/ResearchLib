package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.BrewingLockSupport;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Brewing inside the alchemist cauldron (only called from tryMeltInput). */
@Pseudo
@Mixin(targets = {
        "io.redspace.ironsspellbooks.block.alchemist_cauldron.CauldronPlatformHelper",
        // 3.16 moved the helper here
        "io.redspace.ironsspellbooks.api.backwards_compat.FluidHelper"}, remap = false)
public abstract class IronsCauldronBrewingMixin {

    @Inject(method = "getNonDestructiveBrewingResult", at = @At("HEAD"), cancellable = true)
    private static void researchlib$gate(ItemStack bottle, ItemStack ingredient, Level level,
                                         CallbackInfoReturnable<ItemStack> cir) {
        if (ResearchLibServerConfig.enableBrewingLock()
                && BrewingLockSupport.isStandLocked(List.of(bottle, ItemStack.EMPTY, ItemStack.EMPTY, ingredient))) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
