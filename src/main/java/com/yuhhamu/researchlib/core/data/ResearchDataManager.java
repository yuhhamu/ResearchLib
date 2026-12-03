package com.yuhhamu.researchlib.core.data;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Central access point for all data-driven definitions loaded from datapacks (design doc §6.2 /
 * §7.3 / §7.5). Each nested reload listener repopulates its map whenever the server (re)loads
 * data (world load / {@code /reload}).
 */
public final class ResearchDataManager {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** §53: how many individual science-pack-cost problems to name before summarizing. */
    private static final int MAX_DETAILED_PACK_WARNINGS = 10;

    public static final ResearchCurrencyReloadListener CURRENCIES = new ResearchCurrencyReloadListener();
    public static final ResearchConversionReloadListener CONVERSIONS = new ResearchConversionReloadListener();
    // §24.2.2: must be registered (see onAddReloadListeners below) - and therefore fully applied -
    // before NODES, since research_lib:recipe's Codec resolves "group" references against
    // recipeLockGroups() synchronously while decoding research_node JSON.
    public static final RecipeLockGroupReloadListener RECIPE_LOCK_GROUPS = new RecipeLockGroupReloadListener();
    public static final ResearchNodeReloadListener NODES = new ResearchNodeReloadListener();
    public static final ResearchModuleReloadListener MODULES = new ResearchModuleReloadListener();
    public static final ResearchLabTierReloadListener LAB_TIERS = new ResearchLabTierReloadListener();
    public static final ResearchBenchReloadListener BENCHES = new ResearchBenchReloadListener(); // §6.12
    public static final ResearchTreeReloadListener TREES = new ResearchTreeReloadListener(); // §13.3

    // §13.2/§13.6/§13.8/§13.10 "graph construction pass" cache (also covers the 2026-08-15
    // tree-pack cross-tree-dependency validation pass, which additionally needs the trees map).
    // Computed lazily (rather than via a dedicated reload-listener hook) and memoized against the
    // reload generation of the three listeners it reads.
    //
    // §81 (2026-10-31): 以前はこれを「entries() の参照が前回と違うか」で判定していた。
    // AbstractCodecReloadListener#apply() は毎回 `Map.copyOf(parsed)` で新しいMapを入れる、という
    // 前提だったが、Map.copyOf は要素0件のとき JDK のシングルトン空Mapを返すため、2回連続で
    // 0件だと参照が同一になりグラフが再計算されなかった(データパックを外して /reload → 戻して
    // /reload の片方が取りこぼされる)。世代カウンタは内容に依存しないので必ず無効化できる。
    private static volatile ResolvedResearchGraph graphCache = ResolvedResearchGraph.EMPTY;
    private static volatile int graphCacheNodesGeneration = -1;
    private static volatile int graphCacheCurrenciesGeneration = -1;
    private static volatile int graphCacheTreesGeneration = -1;

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        // §81 (2026-10-31): §13.7 の条件評価に本物の ICondition.IContext を渡す。以前は
        // ICondition.IContext.EMPTY 固定だったため forge:tag_empty 等のタグ参照条件が
        // 正しく評価されていなかった(AbstractCodecReloadListener のフィールド Javadoc 参照)。
        AbstractCodecReloadListener.setConditionContext(event.getConditionContext());
        event.addListener(CURRENCIES);
        event.addListener(CONVERSIONS);
        event.addListener(RECIPE_LOCK_GROUPS); // §24.2.2: must apply before NODES, see field javadoc above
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

    /** §24.2.2: recipe_lock_group id -> parsed group (raw values list, {@link RecipeLockGroup#values()}). */
    public static Map<ResourceLocation, RecipeLockGroup> recipeLockGroups() {
        return RECIPE_LOCK_GROUPS.entries();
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
        int nodesGeneration = NODES.generation();
        int currenciesGeneration = CURRENCIES.generation();
        int treesGeneration = TREES.generation();
        if (nodesGeneration != graphCacheNodesGeneration
                || currenciesGeneration != graphCacheCurrenciesGeneration
                || treesGeneration != graphCacheTreesGeneration) {
            graphCache = ResearchGraphResolver.resolve(nodes(), currencies(), trees());
            graphCacheNodesGeneration = nodesGeneration;
            graphCacheCurrenciesGeneration = currenciesGeneration;
            graphCacheTreesGeneration = treesGeneration;
        }
        return graphCache;
    }

    /**
     * §53 (2026-09-08): startup/reload sanity pass over every node's {@code science_pack_cost},
     * added because design doc §47.3's failure mode ("this node requires a tier-2 pack but the only
     * loaded research_lab_tier accepts tier 1, so it can never progress and the GUI gives no hint
     * why") was completely invisible in the log. Purely diagnostic - nothing is excluded or
     * rewritten. Called from {@code ModEventHandler#onServerStarting}.
     */
    public static void warnAboutSciencePackCosts() {
        Map<ResourceLocation, ResearchConversion> conversions = conversions();
        int maxLabTier = labTiers().values().stream()
                .mapToInt(ResearchLabTier::maxInputSciencePackTier)
                .max()
                .orElse(0);
        List<ResourceLocation> nodeIds = new ArrayList<>(nodes().keySet());
        Collections.sort(nodeIds); // deterministic report order, same rule as ResearchGraphResolver
        int unknownPacks = 0;
        int aboveEveryLabTier = 0;
        int detailed = 0;
        for (ResourceLocation nodeId : nodeIds) {
            ResearchNode node = nodes().get(nodeId);
            if (node == null || node.scienceCost().isEmpty()) {
                continue;
            }
            for (ResourceLocation packId : node.scienceCost().get().packs()) {
                ResearchConversion conversion = conversions.get(packId);
                if (conversion == null) {
                    unknownPacks++;
                    if (detailed++ < MAX_DETAILED_PACK_WARNINGS) {
                        LOGGER.warn("research_lib: research_node {} requires science pack '{}' which is not a loaded research_conversion - this node can never be processed", nodeId, packId);
                    }
                } else if (conversion.tier() > maxLabTier) {
                    aboveEveryLabTier++;
                    if (detailed++ < MAX_DETAILED_PACK_WARNINGS) {
                        LOGGER.warn("research_lib: research_node {} requires science pack '{}' (tier {}), above the highest max_input_science_pack_tier ({}) of any loaded research_lab_tier - no research lab can process this node (design doc §47.3)", nodeId, packId, conversion.tier(), maxLabTier);
                    }
                }
            }
        }
        if (unknownPacks > 0 || aboveEveryLabTier > 0) {
            LOGGER.warn("research_lib: science_pack_cost check - {} unknown pack reference(s), {} pack requirement(s) above every loaded lab tier (max tier {})",
                    unknownPacks, aboveEveryLabTier, maxLabTier);
        } else {
            LOGGER.info("research_lib: science_pack_cost check - all required packs resolve and fit within lab tier {}", maxLabTier);
        }
    }

    private ResearchDataManager() {
    }
}
