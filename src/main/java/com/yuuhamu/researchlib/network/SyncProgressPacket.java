package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.client.ClientResearchProgress;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * S2C: full snapshot of a scope's research progress (design doc §6.9).
 *
 * <p><b>2026-08-14再改訂</b>: {@code currencyPool} (a single scope-wide {@code Map<currency, amount>})
 * was replaced with {@link #nodeProgress} (nodeId -> currency -> amount) to match Factorio's actual
 * behavior of tracking research progress independently per technology rather than in a pool shared
 * across all of them (design doc §6.3/§6.9).
 */
public record SyncProgressPacket(
        Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress,
        Set<ResourceLocation> unlockedNodes,
        ResourceLocation selectedNode,
        List<ResourceLocation> queue
) {

    public static SyncProgressPacket of(ScopeProgress progress) {
        Map<ResourceLocation, Map<ResourceLocation, Long>> copy = new HashMap<>();
        progress.nodeProgress().forEach((nodeId, perCurrency) -> copy.put(nodeId, Map.copyOf(perCurrency)));
        return new SyncProgressPacket(
                Map.copyOf(copy),
                Set.copyOf(progress.unlockedNodes()),
                progress.selectedNode().orElse(null),
                List.copyOf(progress.queue())
        );
    }

    public static void encode(SyncProgressPacket packet, FriendlyByteBuf buf) {
        buf.writeMap(packet.nodeProgress, FriendlyByteBuf::writeResourceLocation,
                (b, perCurrency) -> b.writeMap(perCurrency, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeLong));
        buf.writeCollection(packet.unlockedNodes, FriendlyByteBuf::writeResourceLocation);
        buf.writeBoolean(packet.selectedNode != null);
        if (packet.selectedNode != null) {
            buf.writeResourceLocation(packet.selectedNode);
        }
        buf.writeCollection(packet.queue, FriendlyByteBuf::writeResourceLocation);
    }

    public static SyncProgressPacket decode(FriendlyByteBuf buf) {
        Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = buf.readMap(
                FriendlyByteBuf::readResourceLocation,
                b -> new HashMap<>(b.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readLong)));
        Set<ResourceLocation> unlockedNodes = new HashSet<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        ResourceLocation selectedNode = buf.readBoolean() ? buf.readResourceLocation() : null;
        List<ResourceLocation> queue = new ArrayList<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        return new SyncProgressPacket(nodeProgress, unlockedNodes, selectedNode, queue);
    }

    public static void handle(SyncProgressPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchProgress.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
