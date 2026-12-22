package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spirit fire recipes. */
@Pseudo
@Mixin(targets = "com.klikli_dev.occultism.common.block.SpiritFireBlock", remap = false)
public abstract class OccultismSpiritFireMixin {

    /** Spirit fire has no block entity and item entities are vanilla, so the thrower is the actor. */
    @Inject(method = {"entityInside", "m_7892_"}, at = @At("HEAD"))
    private void researchlib$enter(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (level instanceof ServerLevel serverLevel) {
            GenericCraftGate.enterActor(serverLevel, "occultism", entity);
        } else {
            GenericCraftGate.enterNothing();
        }
    }

    @Inject(method = {"entityInside", "m_7892_"}, at = @At("RETURN"))
    private void researchlib$exit(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
