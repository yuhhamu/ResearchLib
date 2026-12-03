package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.core.lock.LockStatusQuery;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * C2S: requests the §28 lock-status snapshot. This is the second entry point into {@link
 * LockStatusQuery}/{@link LockStatusSyncPacket}, sent by {@code ResearchTreeScreen}'s op-only
 * "ロック状況を確認" button (§31) - the pre-existing {@code /research locks} chat command (§28) is
 * the first and is unchanged.
 *
 * <p><b>Permission (§31 audit finding):</b> the command's op-level-2 gate lives entirely on the
 * Brigadier {@code /research} literal's {@code .requires(source -> source.hasPermission(2))}
 * (§15.2) - Brigadier only resolves the {@code locks} child node by first successfully matching
 * that parent node against the source, so the command path was already safe. But a packet handler
 * is a completely separate entry point that never goes through command parsing at all, so it cannot
 * lean on that {@code .requires(...)} for protection. This handler therefore repeats the same
 * op-level-2 check independently ({@link ServerPlayer#hasPermissions(int)}) before doing anything -
 * without it, adding this packet would have quietly reopened the debug tool to any player, bypassing
 * the command's guard entirely. A request from a non-op sender is silently ignored (no response, no
 * error) so a modified/hostile client can't even use the response-or-not to probe op status.</p>
 */
public record RequestLockStatusPacket() {

    public static void encode(RequestLockStatusPacket packet, FriendlyByteBuf buf) {
        // no payload
    }

    public static RequestLockStatusPacket decode(FriendlyByteBuf buf) {
        return new RequestLockStatusPacket();
    }

    public static void handle(RequestLockStatusPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.hasPermissions(2)) {
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            LockStatusSyncPacket status = LockStatusQuery.build(overworld, scopeKey);
            NetworkHandler.sendLockStatus(player, status);
        });
        ctx.get().setPacketHandled(true);
    }
}
