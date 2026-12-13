package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockEntityInsideMixin {

    @Inject(method = "entityInside", at = @At("HEAD"))
    private void researchlib$enterBlock(Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        GenericCraftGate.enterBlockAt(level, pos);
    }

    @Inject(method = "entityInside", at = @At("RETURN"))
    private void researchlib$exitBlock(Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
