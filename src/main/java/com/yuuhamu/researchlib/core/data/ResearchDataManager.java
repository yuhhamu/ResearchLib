package com.yuuhamu.researchlib.core.data;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;

import java.util.Map;

/**
 * Central access point for all data-driven definitions loaded from datapacks (design doc §6.2 /
 * §7.3 / §7.5). Each nested reload listener repopulates its map whenever the server (re)loads
 * data (world load / {@code /reload}).
 */
public final class ResearchDataManager {

    public static final ResearchCurrencyReloadListener CURRENCIES = new ResearchCurrencyReloadListener();
    public static final ResearchConversionReloadListener CONVERSIONS = new ResearchConversionReloadListener();
    public static final ResearchNodeReloadListener NODES = new ResearchNodeReloadListener();
    public static final ResearchModuleReloadListener MODULES = new ResearchModuleReloadListener();
    public static final ResearchLabTierReloadListener LAB_TIERS = new ResearchLabTierReloadListener();
    public static final ResearchBenchReloadListener BENCHES = new ResearchBenchReloadListener(); // §6.12
    public static final ResearchTreeReloadListener TREES = new ResearchTreeReloadListener(); // §13.3

    // §13.2/§13.6/§13.8/§13.10 "graph construction pass" cache (also covers the 2026-08-15
    // tree-pack cross-tree-dependency validation pass, which additionally needs the trees map).
    // Computed lazily (rather than via a dedicated reload-listener hook) and memoized against the
    // exact node/currency/tree map instances it was built from: AbstractCodecReloadListener#apply()
    // always installs a brand-new Map instance on every reload (`this.entries = Map.copyOf(parsed)`),
    // so a simple reference-identity check is a correct and cheap staleness guard - equivalent in
    // effect to "recomputed exactly once per reload generation" without needing to reason about
    // vanilla's PreparableReloadListener apply-stage ordering/barrier plumbing.
    private static volatile ResolvedResearchGraph graphCache = ResolvedResearchGraph.EMPTY;
    private static volatile Map<ResourceLocation, ResearchNode> graphCacheNodesRef = null;
    private static volatile Map<ResourceLocation, ResearchCurrency> graphCacheCurrenciesRef = null;
    private static volatile Map<ResourceLocation, ResearchTree> graphCacheTreesRef = null;

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(CURRENCIES);
        event.addListener(CONVERSIONS);
        event.addListener(NODES);
        event.addListener(MODULES);
        event.addListener(LAB_TIERS);
        event.addListener(BENCHES);
        event.addListener(TREES);
    }

    public static Map<ResourceLocation, ResearchCurrency> currencies() {
        return CURRENCIES.entries();
    }

    public static Map<ResourceLocation, ResearchConversion> conversions() {
        return CONVERSIONS.entries();
    }

    public static Map<ResourceLocation, ResearchNode> nodes() {
        return NODES.entries();
    }

    public static Map<ResourceLocation, ResearchModule> modules() {
        return MODULES.entries();
    }

    public static Map<ResourceLocation, ResearchLabTier> labTiers() {
        return LAB_TIERS.entries();
    }

    public static Map<ResourceLocation, ResearchBench> benches() {
        return BENCHES.entries();
    }

    public static Map<ResourceLocation, ResearchTree> trees() {
        return TREES.entries();
    }

    /**
     * The resolved research graph (soft-dependency filtering, cycle exclusion, icon fallback,
     * tree-pack cross-tree-dependency validation - design doc §13.2/§13.6/§13.8/§13.10, 2026-08-15
     * tree-pack addition). Everything that reads {@code prerequisites}/{@code cost}/
     * {@code display.icon} for the purpose of eligibility checks, cost checks, auto-layout, or GUI
     * rendering should go through this rather than the raw {@link ResearchNode} fields.
     */
    public static synchronized ResolvedResearchGraph graph() {
        Map<ResourceLocation, ResearchNode> currentNodes = nodes();
        Map<ResourceLocation, ResearchCurrency> currentCurrencies = currencies();
        Map<ResourceLocation, ResearchTree> currentTrees = trees();
        if (currentNodes != graphCacheNodesRef || currentCurrencies != graphCacheCurrenciesRef || currentTrees != graphCacheTreesRef) {
            graphCache = ResearchGraphResolver.resolve(currentNodes, currentCurrencies, currentTrees);
            graphCacheNodesRef = currentNodes;
            graphCacheCurrenciesRef = currentCurrencies;
            graphCacheTreesRef = currentTrees;
        }
        return graphCache;
    }

    private ResearchDataManager() {
    }
}
