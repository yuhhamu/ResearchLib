package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.whoputitthere.PlacementEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Picking a block up with Carry On clears its WhoPutItThere record (via {@code BreakEvent}), but putting
 * it down does not create one: the place event is posted while the position is still empty, and the
 * forced placement (death) posts none. Without a placer, per-player / team scopes treat the machine as
 * locked. Record the carrier once the block is really there, as breaking and re-placing would.
 *
 * <p>The targets are SRG names: {@code m_46597_} = setBlockAndUpdate, {@code m_7731_} = setBlock.</p>
 */
@Pseudo
@Mixin(targets = "tschipp.carryon.common.carry.PlacementHandler", remap = false)
public abstract class CarryOnPlacementMixin {

    @Redirect(method = "tryPlaceBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;m_46597_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private static boolean researchlib$recordCarrier(Level level, BlockPos pos, BlockState state, ServerPlayer player) {
        boolean placed = level.setBlockAndUpdate(pos, state);
        if (placed) {
            researchlib$record(level, pos, player);
        }
        return placed;
    }

    @Redirect(method = "placeCarried", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;m_7731_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private static boolean researchlib$recordCarrierForced(Level level, BlockPos pos, BlockState state, int flags,
                                                           ServerPlayer player) {
        boolean placed = level.setBlock(pos, state, flags);
        if (placed) {
            researchlib$record(level, pos, player);
        }
        return placed;
    }

    /** Hands WhoPutItThere's own handler a place event for the block that is now in the world. */
    private static void researchlib$record(Level level, BlockPos pos, ServerPlayer player) {
        if (level instanceof ServerLevel serverLevel) {
            PlacementEventHandler.onPlace(new BlockEvent.EntityPlaceEvent(
                    BlockSnapshot.create(serverLevel.dimension(), serverLevel, pos),
                    serverLevel.getBlockState(pos.below()), player));
        }
    }
}
