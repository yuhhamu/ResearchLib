package com.yuhhamu.researchlib.mixin;

import com.enderio.api.glider.GliderMovementInfo;
import com.enderio.base.common.hangglider.PlayerMovementHandler;
import com.yuhhamu.researchlib.core.compat.enderio.EnderIOActions;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Player movement is computed on the client, so this has to answer on both sides. The server side also keeps
 * the glider from cancelling fall damage.
 */
@Mixin(value = PlayerMovementHandler.class, remap = false)
public abstract class EnderIOGliderMixin {

    @Inject(method = "calculateGliderMovementInfo", at = @At("RETURN"), cancellable = true)
    private static void researchlib$refuseGlide(Player player, boolean showMessage,
                                                CallbackInfoReturnable<Optional<GliderMovementInfo>> cir) {
        if (cir.getReturnValue().isPresent() && EnderIOActions.glideLocked(player)) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
