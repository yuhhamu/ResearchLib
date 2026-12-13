package com.yuhhamu.researchlib.core.spec;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * §96: research trees and nodes defined by scripts. ResearchLib itself never imports KubeJS - the
 * KubeJS plugin registers a {@link #setProvider provider} that posts {@code ResearchLibEvents.define}
 * and returns what the scripts built, in the published file format ({@link NodeFormat}).
 *
 * <p>{@link #collect} runs once per data reload, from the {@code research_node} reload listener
 * (KubeJS has already loaded the server scripts by then: it wraps the reload's resource manager).</p>
 */
public final class ScriptDefinitions {

    private static final Logger LOGGER = LogUtils.getLogger();

    public record Result(Map<ResourceLocation, JsonElement> nodes, Map<ResourceLocation, JsonElement> trees,
                         Set<ResourceLocation> removedNodes, Set<ResourceLocation> removedTrees,
                         Map<ResourceLocation, JsonElement> labTiers, Map<ResourceLocation, JsonElement> benches,
                         Map<ResourceLocation, JsonElement> conversions) {
        public static final Result EMPTY = new Result(Map.of(), Map.of(), Set.of(), Set.of(), Map.of(), Map.of(), Map.of());

        public Result(Map<ResourceLocation, JsonElement> nodes, Map<ResourceLocation, JsonElement> trees,
                      Set<ResourceLocation> removedNodes, Set<ResourceLocation> removedTrees) {
            this(nodes, trees, removedNodes, removedTrees, Map.of(), Map.of(), Map.of());
        }
    }

    private static volatile Supplier<Result> provider;
    private static volatile Result current = Result.EMPTY;
    private static volatile boolean stale = true;

    public static void invalidate() {
        stale = true;
    }

    public static synchronized void ensureCollected() {
        if (stale) {
            collect();
        }
    }

    public static void setProvider(Supplier<Result> p) {
        provider = p;
    }

    public static synchronized void collect() {
        stale = false;
        Supplier<Result> p = provider;
        if (p == null) {
            current = Result.EMPTY;
            return;
        }
        try {
            Result r = p.get();
            current = r != null ? r : Result.EMPTY;
            if (!current.nodes().isEmpty() || !current.trees().isEmpty()) {
                LOGGER.info("research_lib: scripts defined {} research node(s) and {} tree(s)", current.nodes().size(), current.trees().size());
            }
            if (!current.labTiers().isEmpty() || !current.benches().isEmpty() || !current.conversions().isEmpty()) {
                LOGGER.info("research_lib: scripts changed {} lab(s), {} bench(es) and {} science pack(s)",
                        current.labTiers().size(), current.benches().size(), current.conversions().size());
            }
        } catch (RuntimeException e) {
            LOGGER.error("research_lib: ResearchLibEvents.define failed", e);
            current = Result.EMPTY;
        }
    }

    public static Result current() {
        return current;
    }

    /** True when {@code nodeId} comes from a script - the in-game editor refuses to save those. */
    public static boolean isScriptNode(ResourceLocation nodeId) {
        return current.nodes().containsKey(nodeId);
    }

    private ScriptDefinitions() {
    }
}
