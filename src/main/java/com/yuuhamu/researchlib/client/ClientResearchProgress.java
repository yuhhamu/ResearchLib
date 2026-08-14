package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.network.SyncProgressPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Client-side cache of the last {@code SyncProgressPacket} received (design doc §6.9). */
public final class ClientResearchProgress {

    private static volatile Map<ResourceLocation, Long> currencyPool = Map.of();
    private static volatile Set<ResourceLocation> unlockedNodes = Set.of();
    private static volatile ResourceLocation selectedNode = null;
    private static volatile List<ResourceLocation> queue = List.of();

    public static void apply(SyncProgressPacket packet) {
        currencyPool = packet.currencyPool();
        unlockedNodes = packet.unlockedNodes();
        selectedNode = packet.selectedNode();
        queue = packet.queue();
    }

    public static long getCurrency(ResourceLocation currency) {
        return currencyPool.getOrDefault(currency, 0L);
    }

    public static boolean isUnlocked(ResourceLocation nodeId) {
        return unlockedNodes.contains(nodeId);
    }

    public static ResourceLocation selectedNode() {
        return selectedNode;
    }

    public static List<ResourceLocation> queue() {
        return queue;
    }

    private ClientResearchProgress() {
    }
}
