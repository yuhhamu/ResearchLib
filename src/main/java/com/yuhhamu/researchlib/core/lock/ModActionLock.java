package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Server side {@code research_lib:action} checks for actions that belong to other mods
 * ({@code carryon:carry_block} and the like). On the client every check answers "not locked".
 */
public final class ModActionLock {

    /** True when locked for this player. No message. */
    public static boolean isLocked(@Nullable Player player, ResourceLocation actionId) {
        if (!(player instanceof ServerPlayer serverPlayer) || !gated(actionId)) {
            return false;
        }
        return ActionLockSupport.isActionLocked(serverPlayer.getServer().overworld(), scopeOf(serverPlayer), actionId);
    }

    /** True when locked for this player, telling them which research unlocks it. */
    public static boolean deny(@Nullable Player player, ResourceLocation actionId) {
        if (!isLocked(player, actionId)) {
            return false;
        }
        ServerPlayer serverPlayer = (ServerPlayer) player;
        if (!(serverPlayer instanceof FakePlayer)) {
            serverPlayer.displayClientMessage(ActionLockSupport.lockedMessage(
                    serverPlayer.getServer().overworld(), scopeOf(serverPlayer), actionId), true);
        }
        return true;
    }

    /** True when locked for whoever placed this machine. */
    public static boolean isLockedFor(@Nullable BlockEntity machine, ResourceLocation actionId) {
        if (machine == null || !(machine.getLevel() instanceof ServerLevel level) || !gated(actionId)) {
            return false;
        }
        UUID scope = WhoPutItTherePlacerLookup.placerScopeOf(level, machine.getBlockPos())
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        return ActionLockSupport.isActionLocked(level.getServer().overworld(), scope, actionId);
    }

    private static boolean gated(ResourceLocation actionId) {
        return ResearchLibServerConfig.enableActionLock() && ResearchActionIndex.isActionGated(actionId);
    }

    @Nullable
    private static UUID scopeOf(ServerPlayer player) {
        return player instanceof FakePlayer
                ? GenericCraftGate.scopeForFakePlayer(player)
                : ResearchScopeResolver.get().resolveScopeKey(player);
    }

    private ModActionLock() {
    }
}
