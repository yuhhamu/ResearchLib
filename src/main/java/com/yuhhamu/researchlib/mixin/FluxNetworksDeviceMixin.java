package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.fluxnetworks.FluxLocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.world.ForgeChunkManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sonar.fluxnetworks.common.device.TileFluxDevice;

/**
 * {@code fluxnetworks:chunk_loading}: the switch cannot be turned on, and a device that is already
 * loading its chunk lets go of it (checked once a second).
 */
@Pseudo
@Mixin(targets = "sonar.fluxnetworks.common.device.TileFluxDevice", remap = false)
public abstract class FluxNetworksDeviceMixin {

    @Shadow(remap = false)
    private Player mPlayerUsing;

    @Shadow(remap = false)
    public abstract boolean isForcedLoading();

    @Shadow(remap = false)
    public abstract void setForcedLoading(boolean forced);

    @Shadow(remap = false)
    public abstract void sendBlockUpdate();

    @Shadow(remap = false)
    public abstract void markChunkUnsaved();

    /** Type 19 is the settings the owner edited in the GUI. */
    @Inject(method = "readCustomTag", at = @At("HEAD"))
    private void researchlib$refuseChunkLoading(CompoundTag tag, byte type, CallbackInfo ci) {
        TileFluxDevice device = (TileFluxDevice) (Object) this;
        if (type == 19 && tag.getBoolean("forcedLoading")
                && FluxLocks.isLockedFor(device, FluxLocks.CHUNK_LOADING)) {
            tag.putBoolean("forcedLoading", false);
            FluxLocks.notify(device, mPlayerUsing, FluxLocks.CHUNK_LOADING);
        }
    }

    @Inject(method = "onServerTick", at = @At("HEAD"))
    private void researchlib$releaseChunk(CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (!isForcedLoading() || !(self.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0
                || !FluxLocks.isLockedFor((TileFluxDevice) self, FluxLocks.CHUNK_LOADING)) {
            return;
        }
        ChunkPos chunk = new ChunkPos(self.getBlockPos());
        ForgeChunkManager.forceChunk(level, "fluxnetworks", self.getBlockPos(), chunk.x, chunk.z, false, true);
        setForcedLoading(false);
        sendBlockUpdate();
        markChunkUnsaved();
    }
}
