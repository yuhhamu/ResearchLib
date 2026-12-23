package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.integrateddynamics.IdOperatorLocks;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.cyclops.integrateddynamics.api.logicprogrammer.ILogicProgrammerElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Logic Programmer (block and portable) does not write a locked operator onto a variable card. */
@Pseudo
@Mixin(targets = "org.cyclops.integrateddynamics.inventory.container.ContainerLogicProgrammerBase", remap = false)
public abstract class IdLogicProgrammerMixin {

    @Shadow(remap = false)
    private ILogicProgrammerElement activeElement;

    @Inject(method = "canWriteActiveElement", at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedOperator(CallbackInfoReturnable<Boolean> cir) {
        Player player = ((CyclopsContainerPlayerAccessor) this).researchlib$player();
        if (cir.getReturnValueZ() && player instanceof ServerPlayer
                && ResearchLibServerConfig.enableElementLock()
                && IdOperatorLocks.isLocked(player, activeElement)) {
            InstallLock.notify(player);
            // The client writes the card on its own prediction; put it back.
            ((AbstractContainerMenu) (Object) this).broadcastFullState();
            cir.setReturnValue(false);
        }
    }
}
