package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** C2S: remove a node from the research queue (design doc §6.4). */
public record DequeueNodePacket(ResourceLocation nodeId) {

    public static void encode(DequeueNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static DequeueNodePacket decode(FriendlyByteBuf buf) {
        return new DequeueNodePacket(buf.readResourceLocation());
    }

    public static void handle(DequeueNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            ResearchProgressStore.removeFromQueue(overworld, scopeKey, packet.nodeId);
            NetworkHandler.syncToScope(overworld, scopeKey);
        });
        ctx.get().setPacketHandled(true);
    }
}
