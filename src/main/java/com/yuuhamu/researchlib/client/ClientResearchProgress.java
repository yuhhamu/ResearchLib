package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.network.SyncProgressPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client-side cache of the last {@code SyncProgressPacket} received (design doc §6.9).
 *
 * <p><b>2026-08-14再改訂</b>: tracks progress per node (matching Factorio's per-technology progress
 * retention, §6.3) rather than a single scope-wide currency pool.
 */
public final class ClientResearchProgress {

    private static volatile Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = Map.of();
    private static volatile Set<ResourceLocation> unlockedNodes = Set.of();
    private static volatile ResourceLocation selectedNode = null;
    private static volatile List<ResourceLocation> queue = List.of();

    public static void apply(SyncProgressPacket packet) {
        nodeProgress = packet.nodeProgress();
        unlockedNodes = packet.unlockedNodes();
        selectedNode = packet.selectedNode();
        queue = packet.queue();
    }

    /** {@code nodeId}'s own accumulated progress for {@code currency} (0 if never contributed to, §6.3). */
    public static long getNodeCurrency(ResourceLocation nodeId, ResourceLocation currency) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.get(nodeId);
        return perCurrency == null ? 0L : perCurrency.getOrDefault(currency, 0L);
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
