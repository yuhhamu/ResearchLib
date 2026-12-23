package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** Action {@code create:train_assembly}: the station screen and computers both end in {@code assemble}. */
@Mixin(value = StationBlockEntity.class, remap = false)
public abstract class CreateStationAssemblyMixin {

    @Unique
    private static final ResourceLocation researchlib$TRAIN_ASSEMBLY = new ResourceLocation("create", "train_assembly");

    @Inject(method = "assemble", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateAssembly(UUID playerId, CallbackInfo ci) {
        BlockEntity station = (BlockEntity) (Object) this;
        if (station.getLevel() == null || station.getLevel().getServer() == null) {
            return;
        }
        ServerPlayer player = playerId == null ? null
                : station.getLevel().getServer().getPlayerList().getPlayer(playerId);
        if (player != null ? ModActionLock.deny(player, researchlib$TRAIN_ASSEMBLY)
                : ModActionLock.isLockedFor(station, researchlib$TRAIN_ASSEMBLY)) {
            ci.cancel();
        }
    }
}
