package com.yuhhamu.researchlib.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** C2S: explicit re-sync request, sent when the research tree GUI is opened (design doc §6.9). */
public record RequestSyncPacket() {

    public static void encode(RequestSyncPacket packet, FriendlyByteBuf buf) {
        // no payload
    }

    public static RequestSyncPacket decode(FriendlyByteBuf buf) {
        return new RequestSyncPacket();
    }

    public static void handle(RequestSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                NetworkHandler.syncToPlayer(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
