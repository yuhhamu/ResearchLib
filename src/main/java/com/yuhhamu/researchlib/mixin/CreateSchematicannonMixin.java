package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.yuhhamu.researchlib.core.lock.BlockLockKind;
import com.yuhhamu.researchlib.core.lock.ElementLockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SchematicannonBlockEntity.class, remap = false)
public abstract class CreateSchematicannonMixin {

    @Inject(method = "shouldPlace", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLockedBlock(BlockPos pos, BlockState state, BlockEntity blockEntity, BlockState toReplace,
                                             BlockState toReplaceOther, boolean isNormalCube,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && ElementLockSupport.isBlockLockedFor((BlockEntity) (Object) this,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()), BlockLockKind.PLACE)) {
            cir.setReturnValue(false);
        }
    }
}
