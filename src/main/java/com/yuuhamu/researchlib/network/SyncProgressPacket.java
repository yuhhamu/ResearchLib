package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.client.ClientResearchProgress;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** S2C: full snapshot of a scope's research progress (design doc §6.9). */
public record SyncProgressPacket(
        Map<ResourceLocation, Long> currencyPool,
        Set<ResourceLocation> unlockedNodes,
        ResourceLocation selectedNode,
        List<ResourceLocation> queue
) {

    public static SyncProgressPacket of(ScopeProgress progress) {
        return new SyncProgressPacket(
                Map.copyOf(progress.currencyPool()),
                Set.copyOf(progress.unlockedNodes()),
                progress.selectedNode().orElse(null),
                List.copyOf(progress.queue())
        );
    }

    public static void encode(SyncProgressPacket packet, FriendlyByteBuf buf) {
        buf.writeMap(packet.currencyPool, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeLong);
        buf.writeCollection(packet.unlockedNodes, FriendlyByteBuf::writeResourceLocation);
        buf.writeBoolean(packet.selectedNode != null);
        if (packet.selectedNode != null) {
            buf.writeResourceLocation(packet.selectedNode);
        }
        buf.writeCollection(packet.queue, FriendlyByteBuf::writeResourceLocation);
    }

    public static SyncProgressPacket decode(FriendlyByteBuf buf) {
        Map<ResourceLocation, Long> currencyPool = buf.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readLong);
        Set<ResourceLocation> unlockedNodes = new HashSet<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        ResourceLocation selectedNode = buf.readBoolean() ? buf.readResourceLocation() : null;
        List<ResourceLocation> queue = new ArrayList<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        return new SyncProgressPacket(currencyPool, unlockedNodes, selectedNode, queue);
    }

    public static void handle(SyncProgressPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchProgress.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
