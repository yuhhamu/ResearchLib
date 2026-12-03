package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Client-side cache of the last {@code TreeSyncPacket} received (design doc §6.6/§6.9). */
public final class ClientResearchTreeData {

    private static volatile List<TreeSyncPacket.NodeEntry> nodes = List.of();
    private static volatile Map<ResourceLocation, TreeSyncPacket.NodeEntry> nodesById = Map.of();
    private static volatile Map<ResourceLocation, TreeSyncPacket.CurrencyEntry> currencies = Map.of();
    private static volatile Map<ResourceLocation, TreeSyncPacket.ConversionEntry> conversions = Map.of();
    private static volatile Map<ResourceLocation, ResourceLocation> recipeToNode = Map.of();
    /**
     * §81: monotonically increasing "which sync is this" counter, bumped once per {@link #apply}.
     * Everything on the client that derives a cache from the synced tree - the tree screen's
     * click-filter layout, its per-node icon/pack/unlock-row caches - keeps the generation it was
     * built from and rebuilds when this no longer matches. Before §81 the tree screen's
     * {@code filterLayout} survived a re-sync unnoticed, so a node that entered the subset after the
     * filter was computed silently fell back to its full-tree coordinates and was drawn far off on
     * its own.
     */
    private static volatile int generation;

    public static void apply(TreeSyncPacket packet) {
        nodes = packet.nodes();
        // §81: the same defensive merge function {@code recipeToNode} has carried since §63, now on
        // all four maps. A single duplicate id in any of them used to throw IllegalStateException out
        // of the two-arg toMap and take the WHOLE tree sync down (no nodes, no currencies, an empty
        // tree screen) rather than losing one entry. Keep the first, matching §63's rationale.
        nodesById = packet.nodes().stream()
                .collect(Collectors.toMap(TreeSyncPacket.NodeEntry::id, n -> n, (first, second) -> first));
        currencies = packet.currencies().stream()
                .collect(Collectors.toMap(TreeSyncPacket.CurrencyEntry::id, c -> c, (first, second) -> first));
        conversions = packet.conversions().stream()
                .collect(Collectors.toMap(TreeSyncPacket.ConversionEntry::id, c -> c, (first, second) -> first));
        recipeToNode = packet.recipeLinks().stream()
                // §63: merge function added defensively - the server sends one entry per recipe
                // (ResearchRecipeIndex's representative map is keyed by recipe id), but the two-arg
                // toMap would throw IllegalStateException on the client for a duplicate, taking the
                // whole tree sync down. Keep the first, which is the deterministic lowest-sorted one.
                .collect(Collectors.toMap(TreeSyncPacket.RecipeLinkEntry::recipeId, TreeSyncPacket.RecipeLinkEntry::nodeId,
                        (first, second) -> first));
        // §63: recipe -> revealing nodes / live lock state for the JEI overlay (see that class).
        ClientRecipeLockView.rebuild(packet);
        // §73.15: the brewing counterpart, rebuilt from the same packet's per-node reveals.
        ClientBrewingLockView.rebuild(packet);
        // §81: bumped LAST, so a cache that reads the generation always sees it alongside data that
        // is already fully applied.
        generation++;
    }

    /** §81: see {@link #generation} - the current sync generation, for cache invalidation. */
    public static int generation() {
        return generation;
    }

    /**
     * §81: drops everything back to the pre-login empty state. Called from the
     * {@code ClientPlayerNetworkEvent.LoggingOut} handler: these are {@code static} fields on a
     * client-side singleton, so without this the previous world's nodes/currencies stayed visible
     * (and were consulted by the JEI overlays) after disconnecting, and reappeared on the title
     * screen's next GUI. The generation keeps counting UP rather than resetting to 0, so a cache
     * built before the logout can never collide with one built after it.
     */
    public static void reset() {
        nodes = List.of();
        nodesById = Map.of();
        currencies = Map.of();
        conversions = Map.of();
        recipeToNode = Map.of();
        generation++;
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

    /** The synced {@code research_conversion} for {@code id}, or {@code null} if not found (Factorio-style cost display, 2026-08-16). */
    public static TreeSyncPacket.ConversionEntry conversion(ResourceLocation id) {
        return conversions.get(id);
    }

    /** Every synced {@code research_conversion} entry (§41, 2026-08-19: the research node editor's
     * science-pack cost-card UI needs to enumerate all conversions to match them against the
     * {@code research_lib:science_packs} item tag - unlike {@link #conversion(ResourceLocation)}
     * this isn't keyed by a single known id). */
    public static List<TreeSyncPacket.ConversionEntry> conversions() {
        return List.copyOf(conversions.values());
    }

    private ClientResearchTreeData() {
    }
}
