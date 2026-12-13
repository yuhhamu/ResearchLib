package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {

    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Inject(method = "tick()V", at = @At("HEAD"))
    private void researchlib$enterMachine(CallbackInfo ci) {
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            GenericCraftGate.enterMachine(blockEntity);
        }
    }

    @Inject(method = "tick()V", at = @At("RETURN"))
    private void researchlib$exitMachine(CallbackInfo ci) {
        GenericCraftGate.exitMachine();
    }
}
