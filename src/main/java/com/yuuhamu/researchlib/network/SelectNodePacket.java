package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** C2S: select a node as the current research target (design doc §6.4). */
public record SelectNodePacket(ResourceLocation nodeId) {

    public static void encode(SelectNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static SelectNodePacket decode(FriendlyByteBuf buf) {
        return new SelectNodePacket(buf.readResourceLocation());
    }

    public static void handle(SelectNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            ResearchNode node = ResearchDataManager.nodes().get(packet.nodeId);
            // §6.10: trigger nodes are never selectable - they unlock on their own via
            // TriggerUnlockHandler, independent of the single-selection queue.
            if (node != null && node.trigger().isEmpty()
                    && ResearchProgressStore.prerequisitesMet(overworld, scopeKey, packet.nodeId)
                    && !ResearchProgressStore.isUnlocked(overworld, scopeKey, packet.nodeId)) {
                ResearchProgressStore.select(overworld, scopeKey, packet.nodeId);
                NetworkHandler.syncToScope(overworld, scopeKey);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
