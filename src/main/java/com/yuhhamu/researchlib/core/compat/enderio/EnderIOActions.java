package com.yuhhamu.researchlib.core.compat.enderio;

import com.yuhhamu.researchlib.client.ClientActionLockView;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

public final class EnderIOActions {

    public static final ResourceLocation WARP = new ResourceLocation("enderio", "warp");
    public static final ResourceLocation GLIDE = new ResourceLocation("enderio", "glide");

    private static final int MESSAGE_INTERVAL_TICKS = 20;

    public static boolean glideLocked(Player player) {
        if (player instanceof ServerPlayer) {
            return player.tickCount % MESSAGE_INTERVAL_TICKS == 0
                    ? ModActionLock.deny(player, GLIDE)
                    : ModActionLock.isLocked(player, GLIDE);
        }
        return player.level().isClientSide() && Boolean.TRUE.equals(DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> ClientActionLockView.isLocked(GLIDE)));
    }

    private EnderIOActions() {
    }
}
