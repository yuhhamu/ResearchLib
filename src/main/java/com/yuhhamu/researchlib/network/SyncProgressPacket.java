package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientResearchProgress;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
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
        /** §74 (2026-09-28, was §42's {@code scienceCycles}): nodeId -> the scope's <b>shared</b>
         * accumulated work toward its {@code science_pack_cost}, in {@code ResearchWork} units. The
         * authoritative baseline the client draws from; between two of these snapshots the bar is
         * carried forward by {@code ResearchEtaPacket}'s work/rate pair. */
        Map<ResourceLocation, Long> scienceWork,
        /** §71 (F-7, 2026-09-10): nodeId -> completed level count for levelled/infinite nodes
         * ({@code ResearchNode.levels}). Absent key = 0 levels done; a node without {@code levels}
         * never appears here at all, so this map is empty in a pack that uses no levelled research. */
        Map<ResourceLocation, Integer> nodeLevels,
        Set<ResourceLocation> unlockedNodes,
        /** §72 (2026-09-10): the infinite nodes whose 🔁 "re-queue on completion" toggle is on
         * ({@code ScopeProgress.repeatNodes}). Empty for any pack with no infinite research. */
        Set<ResourceLocation> repeatNodes,
        /** §60: the research queue, front-to-back. Its <b>head is the node currently being
         * researched</b> - there is no separate "selected node" field on the wire any more, exactly
         * as there is none in {@code ScopeProgress}. */
        List<ResourceLocation> queue
) {

    public static SyncProgressPacket of(ScopeProgress progress) {
        Map<ResourceLocation, Map<ResourceLocation, Long>> copy = new HashMap<>();
        progress.nodeProgress().forEach((nodeId, perCurrency) -> copy.put(nodeId, Map.copyOf(perCurrency)));
        return new SyncProgressPacket(
                Map.copyOf(copy),
                Map.copyOf(progress.scienceWorkView()),
                Map.copyOf(progress.nodeLevelsView()),
                Set.copyOf(progress.unlockedNodes()),
                Set.copyOf(progress.repeatNodes()),
                List.copyOf(progress.queue())
        );
    }

    public static void encode(SyncProgressPacket packet, FriendlyByteBuf buf) {
        buf.writeMap(packet.nodeProgress, FriendlyByteBuf::writeResourceLocation,
                (b, perCurrency) -> b.writeMap(perCurrency, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeLong));
        buf.writeMap(packet.scienceWork, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeVarLong);
        buf.writeMap(packet.nodeLevels, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeVarInt);
        buf.writeCollection(packet.unlockedNodes, FriendlyByteBuf::writeResourceLocation);
        buf.writeCollection(packet.repeatNodes, FriendlyByteBuf::writeResourceLocation);
        buf.writeCollection(packet.queue, FriendlyByteBuf::writeResourceLocation);
    }

    public static SyncProgressPacket decode(FriendlyByteBuf buf) {
        Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = buf.readMap(
                FriendlyByteBuf::readResourceLocation,
                b -> new HashMap<>(b.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readLong)));
        Map<ResourceLocation, Long> scienceWork = new HashMap<>(buf.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readVarLong));
        Map<ResourceLocation, Integer> nodeLevels = new HashMap<>(buf.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readVarInt));
        Set<ResourceLocation> unlockedNodes = new HashSet<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        Set<ResourceLocation> repeatNodes = new HashSet<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        List<ResourceLocation> queue = new ArrayList<>(buf.readList(FriendlyByteBuf::readResourceLocation));
        return new SyncProgressPacket(nodeProgress, scienceWork, nodeLevels, unlockedNodes, repeatNodes, queue);
    }

    public static void handle(SyncProgressPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchProgress.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
