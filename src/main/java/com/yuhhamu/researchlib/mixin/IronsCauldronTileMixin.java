package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.BrewingLockSupport;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The cauldron also runs vanilla / Forge brewing recipes; the brewing locks use the cauldron placer. */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.block.alchemist_cauldron.AlchemistCauldronTile", remap = false)
public abstract class IronsCauldronTileMixin {

    @Inject(method = "tryMeltInput", at = @At("HEAD"))
    private void researchlib$enterStand(ItemStack stack, CallbackInfo ci) {
        BlockEntity cauldron = (BlockEntity) (Object) this;
        BrewingLockSupport.enterStand(cauldron.getLevel(), cauldron.getBlockPos());
    }

    @Inject(method = "tryMeltInput", at = @At("RETURN"))
    private void researchlib$exitStand(ItemStack stack, CallbackInfo ci) {
        BrewingLockSupport.exitStand();
    }
}
