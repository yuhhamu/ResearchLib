package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.ModActionLock;
import dev.architectury.event.EventResult;
import dev.architectury.utils.value.IntValue;
import dev.ftb.mods.ftbultimine.FTBUltiminePlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code ftbultimine:ultimine_break}, {@code ftbultimine:ultimine_rightclick} and one
 * {@code ftbultimine:shape/<id>} per shape. A refused operation passes, so the block is broken or used
 * on its own as without Ultimine.
 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbultimine.FTBUltimine", remap = false)
public abstract class FtbUltimineActionMixin {

    @Unique
    private static final ResourceLocation researchlib$BREAK = new ResourceLocation("ftbultimine", "ultimine_break");

    @Unique
    private static final ResourceLocation researchlib$RIGHT_CLICK =
            new ResourceLocation("ftbultimine", "ultimine_rightclick");

    @Shadow(remap = false)
    public abstract FTBUltiminePlayerData getOrCreatePlayerData(Player player);

    @Inject(method = "blockBroken", cancellable = true, at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbultimine/FTBUltiminePlayerData;hasCachedPositions()Z"))
    private void researchlib$lockBreak(Level level, BlockPos pos, BlockState state, ServerPlayer player,
                                       IntValue xp, CallbackInfoReturnable<EventResult> cir) {
        if (researchlib$denied(player, researchlib$BREAK)) {
            cir.setReturnValue(EventResult.pass());
        }
    }

    @Inject(method = "blockRightClick", cancellable = true, at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbultimine/FTBUltiminePlayerData;hasCachedPositions()Z"))
    private void researchlib$lockRightClick(Player player, InteractionHand hand, BlockPos pos, Direction face,
                                            CallbackInfoReturnable<EventResult> cir) {
        if (researchlib$denied(player, researchlib$RIGHT_CLICK)) {
            cir.setReturnValue(EventResult.pass());
        }
    }

    @Unique
    private boolean researchlib$denied(Player player, ResourceLocation operation) {
        if (ModActionLock.deny(player, operation)) {
            return true;
        }
        String shape = getOrCreatePlayerData(player).getCurrentShape().getName();
        return ModActionLock.deny(player, new ResourceLocation("ftbultimine", "shape/" + shape));
    }
}
