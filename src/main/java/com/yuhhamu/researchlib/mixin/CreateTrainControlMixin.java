package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.AllPackets;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsStopControllingPacket;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/** Action {@code create:train_driving}: taking the controls and every input while holding them. */
@Mixin(value = CarriageContraptionEntity.class, remap = false)
public abstract class CreateTrainControlMixin {

    @Unique
    private static final ResourceLocation researchlib$TRAIN_DRIVING = new ResourceLocation("create", "train_driving");

    @Inject(method = "startControlling", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateStart(BlockPos controlsPos, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer serverPlayer
                && ModActionLock.isLocked(serverPlayer, researchlib$TRAIN_DRIVING)) {
            // The client has already taken the controls on its own; tell it to let go. That writes over the
            // action bar, so the lock message goes out after it.
            AllPackets.getChannel().send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new ControlsStopControllingPacket());
            ModActionLock.deny(serverPlayer, researchlib$TRAIN_DRIVING);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "control", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateInput(BlockPos controlsPos, Collection<Integer> keys, Player player,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (ModActionLock.deny(player, researchlib$TRAIN_DRIVING)) {
            cir.setReturnValue(false);
        }
    }
}
