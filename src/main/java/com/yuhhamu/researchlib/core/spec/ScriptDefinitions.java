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
                         Set<ResourceLocation> removedNodes, Set<ResourceLocation> removedTrees) {
        public static final Result EMPTY = new Result(Map.of(), Map.of(), Set.of(), Set.of());
    }

    private static volatile Supplier<Result> provider;
    private static volatile Result current = Result.EMPTY;

    public static void setProvider(Supplier<Result> p) {
        provider = p;
    }

    public static void collect() {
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
