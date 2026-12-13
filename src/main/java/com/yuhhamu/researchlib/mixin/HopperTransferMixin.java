package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
public abstract class HopperTransferMixin {

    @Inject(method = "insertHook", at = @At("HEAD"))
    private static void researchlib$enterTarget(HopperBlockEntity hopper, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.enterBlockAt(hopper.getLevel(),
                hopper.getBlockPos().relative(hopper.getBlockState().getValue(HopperBlock.FACING)));
    }

    @Inject(method = "insertHook", at = @At("RETURN"))
    private static void researchlib$exitTarget(HopperBlockEntity hopper, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.exit();
    }
}
