package com.yuhhamu.researchlib.core.compat.generic;

import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;

/**
 * {@link GenericCraftGate} decision for menus that know their player but run no recipe lookup, on
 * both sides (the client view only keeps a predicted result from flashing up).
 */
public final class PlayerRecipeGate {

    public static boolean isLocked(@Nullable Player player, ResourceLocation recipeId) {
        if (player == null) {
            return false;
        }
        if (player.level().isClientSide()) {
            return Boolean.TRUE.equals(DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> ClientRecipeLockView.isLocked(recipeId)));
        }
        return GenericCraftGate.isLockedForPlayer(player, recipeId);
    }

    private PlayerRecipeGate() {
    }
}
