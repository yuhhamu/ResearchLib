package com.yuhhamu.researchlib.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S: requests the in-game research tree editor's data snapshot (opens {@code
 * ResearchNodeEditorScreen} client-side on response), sent by {@code /research editor} indirectly
 * (the command builds and sends {@link EditorSyncPacket} directly server-side, exactly like
 * {@code /research locks} does for {@link LockStatusSyncPacket}) and directly by {@code
 * ResearchTreeScreen}'s op-only "編集モードへ" button, mirroring {@link RequestLockStatusPacket}'s
 * two-entry-point pattern (§31) precisely.
 *
 * <p>Permission is re-checked independently here ({@link ServerPlayer#hasPermissions(int)}) rather
 * than relying on the command tree's {@code .requires(...)} - same reasoning as {@link
 * RequestLockStatusPacket}'s Javadoc: a packet handler is a separate entry point from command
 * parsing and must not lean on Brigadier's guard. A request from a non-op sender is silently
 * ignored.</p>
 */
public record RequestEditorDataPacket() {

    public static void encode(RequestEditorDataPacket packet, FriendlyByteBuf buf) {
        // no payload
    }

    public static RequestEditorDataPacket decode(FriendlyByteBuf buf) {
        return new RequestEditorDataPacket();
    }

    public static void handle(RequestEditorDataPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.hasPermissions(2)) {
                return;
            }
            NetworkHandler.sendEditorSync(player, NetworkHandler.buildEditorSyncPacket());
        });
        ctx.get().setPacketHandled(true);
    }
}
