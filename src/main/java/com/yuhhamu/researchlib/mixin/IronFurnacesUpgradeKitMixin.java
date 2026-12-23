package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.ironfurnaces.IronFurnacesUpgradeLock;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Upgrade kits replace a placed furnace with a higher tier one. */
@Pseudo
@Mixin(targets = "ironfurnaces.items.upgrades.ItemUpgrade", remap = false)
public abstract class IronFurnacesUpgradeKitMixin {

    @Shadow(remap = false)
    private Block from;

    @Shadow(remap = false)
    private Block to;

    @Inject(method = {"useOn", "m_6225_"}, at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedUpgrade(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (IronFurnacesUpgradeLock.deny(context, from, to)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
