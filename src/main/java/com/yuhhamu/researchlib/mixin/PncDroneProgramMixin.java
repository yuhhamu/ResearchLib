package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.pneumaticcraft.PncProgWidgetLocks;
import com.yuhhamu.researchlib.core.lock.ElementLockSupport;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import me.desht.pneumaticcraft.common.drone.IDroneBase;
import me.desht.pneumaticcraft.common.drone.progwidgets.IProgWidget;
import me.desht.pneumaticcraft.common.entity.drone.AmadroneEntity;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.UUID;

/**
 * A drone (by its owner) or Programmable Controller (by its placer) does not run a program that holds
 * a locked piece, however the program got there. Sub-programs of External Program pieces have their
 * own manager and are checked the same way.
 */
@Pseudo
@Mixin(targets = "me.desht.pneumaticcraft.common.drone.ai.DroneAIManager", remap = false)
public abstract class PncDroneProgramMixin {

    @Shadow(remap = false)
    @Final
    private IDroneBase drone;

    @Shadow(remap = false)
    private List<IProgWidget> progWidgets;

    @Unique
    private List<IProgWidget> researchlib$checked;
    @Unique
    private int researchlib$ticksLeft;
    @Unique
    private boolean researchlib$locked;

    @Inject(method = "onUpdateTasks", at = @At("HEAD"), cancellable = true)
    private void researchlib$haltLockedProgram(CallbackInfo ci) {
        if (researchlib$checked != progWidgets || --researchlib$ticksLeft <= 0) {
            boolean wasLocked = researchlib$locked;
            researchlib$checked = progWidgets;
            researchlib$ticksLeft = 20;
            researchlib$locked = researchlib$isLocked(!wasLocked);
        }
        if (researchlib$locked) {
            ci.cancel();
        }
    }

    @Unique
    private boolean researchlib$isLocked(boolean notify) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || progWidgets == null || drone instanceof AmadroneEntity) {
            return false;
        }
        for (ResourceLocation id : PncProgWidgetLocks.gatedIds(progWidgets)) {
            if (drone instanceof DroneEntity entity) {
                UUID owner = entity.getOwnerUUID();
                UUID scope = owner != null
                        ? ResearchScopeResolver.get().resolveScopeKeyForPlayer(owner)
                        : ResearchScopeResolver.get().scopeForUnknownActor().orElse(null);
                if (ElementLockSupport.isItemLocked(server.overworld(), scope, id, ItemLockKind.INSTALL)) {
                    if (notify && owner != null) {
                        InstallLock.notify(server.getPlayerList().getPlayer(owner));
                    }
                    return true;
                }
            } else if (drone instanceof BlockEntity controller
                    && ElementLockSupport.isItemLockedFor(controller, id, ItemLockKind.INSTALL)) {
                return true;
            }
        }
        return false;
    }
}
