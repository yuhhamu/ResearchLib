package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DropperBlock.class)
public abstract class DropperTransferMixin {

    @Inject(method = "dispenseFrom", at = @At("HEAD"))
    private void researchlib$enterTarget(ServerLevel level, BlockPos pos, CallbackInfo ci) {
        GenericCraftGate.enterBlockAt(level, pos.relative(level.getBlockState(pos).getValue(DispenserBlock.FACING)));
    }

    @Inject(method = "dispenseFrom", at = @At("RETURN"))
    private void researchlib$exitTarget(ServerLevel level, BlockPos pos, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
