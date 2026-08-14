package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** C2S: drag-reorder the research queue (design doc §6.4). */
public record ReorderQueuePacket(List<ResourceLocation> newOrder) {

    public static void encode(ReorderQueuePacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.newOrder, FriendlyByteBuf::writeResourceLocation);
    }

    public static ReorderQueuePacket decode(FriendlyByteBuf buf) {
        return new ReorderQueuePacket(new ArrayList<>(buf.readList(FriendlyByteBuf::readResourceLocation)));
    }

    public static void handle(ReorderQueuePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            ResearchProgressStore.reorderQueue(overworld, scopeKey, packet.newOrder);
            NetworkHandler.syncToScope(overworld, scopeKey);
        });
        ctx.get().setPacketHandled(true);
    }
}
