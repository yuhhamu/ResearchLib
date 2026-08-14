package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Client-side cache of the last {@code TreeSyncPacket} received (design doc §6.6/§6.9). */
public final class ClientResearchTreeData {

    private static volatile List<TreeSyncPacket.NodeEntry> nodes = List.of();
    private static volatile Map<ResourceLocation, TreeSyncPacket.NodeEntry> nodesById = Map.of();
    private static volatile Map<ResourceLocation, TreeSyncPacket.CurrencyEntry> currencies = Map.of();
    private static volatile Map<ResourceLocation, ResourceLocation> recipeToNode = Map.of();

    public static void apply(TreeSyncPacket packet) {
        nodes = packet.nodes();
        nodesById = packet.nodes().stream().collect(Collectors.toMap(TreeSyncPacket.NodeEntry::id, n -> n));
        currencies = packet.currencies().stream().collect(Collectors.toMap(TreeSyncPacket.CurrencyEntry::id, c -> c));
        recipeToNode = packet.recipeLinks().stream()
                .collect(Collectors.toMap(TreeSyncPacket.RecipeLinkEntry::recipeId, TreeSyncPacket.RecipeLinkEntry::nodeId));
    }

    /** The research node that unlocks {@code recipeId}, if any (design doc §12.2, for the JEI button). */
    public static ResourceLocation nodeForRecipe(ResourceLocation recipeId) {
        return recipeToNode.get(recipeId);
    }

    public static List<TreeSyncPacket.NodeEntry> nodes() {
        return nodes;
    }

    public static TreeSyncPacket.NodeEntry node(ResourceLocation id) {
        return nodesById.get(id);
    }

    public static TreeSyncPacket.CurrencyEntry currency(ResourceLocation id) {
        return currencies.get(id);
    }

    private ClientResearchTreeData() {
    }
}
