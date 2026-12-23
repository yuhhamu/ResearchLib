package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.pneumaticcraft.PncProgWidgetLocks;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import me.desht.pneumaticcraft.common.drone.progwidgets.IProgWidget;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Refuses to write a program holding a locked piece into a drone or other programmable item. */
@Pseudo
@Mixin(targets = "me.desht.pneumaticcraft.common.block.entity.ProgrammerBlockEntity", remap = false)
public abstract class PncProgrammerMixin {

    @Shadow(remap = false)
    @Final
    public List<IProgWidget> progWidgets;

    @Inject(method = "tryProgramDrone", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedPieces(Player player, CallbackInfo ci) {
        BlockEntity programmer = (BlockEntity) (Object) this;
        for (ResourceLocation id : PncProgWidgetLocks.gatedIds(progWidgets)) {
            boolean locked = player instanceof ServerPlayer
                    ? InstallLock.isLockedFor(player, id)
                    : InstallLock.isLocked(id, programmer);
            if (locked) {
                InstallLock.notify(player);
                ci.cancel();
                return;
            }
        }
    }
}
