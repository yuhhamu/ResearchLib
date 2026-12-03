package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.spec.NodeFormat;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/research_node/*.json}. §96: files use the published format
 * ({@link NodeFormat}); KubeJS-defined nodes ({@code ResearchLibEvents.define}) are merged in here.
 */
public final class ResearchNodeReloadListener extends AbstractCodecReloadListener<ResearchNode> {

    private static final Logger LOGGER = LogUtils.getLogger();

    public ResearchNodeReloadListener() {
        super(ResearchNode.CODEC, "research_node", "research nodes");
    }

    @Override
    protected void beforeApply() {
        // NODES applies before TREES, so this is the one place per reload that asks the scripts.
        ScriptDefinitions.collect();
    }

    @Override
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return ScriptDefinitions.current().nodes();
    }

    @Override
    protected Set<ResourceLocation> scriptRemovals() {
        return ScriptDefinitions.current().removedNodes();
    }

    @Override
    protected JsonElement toInternal(ResourceLocation id, JsonElement json) {
        if (json.isJsonObject()) {
            List<String> unknown = NodeFormat.unknownKeys(json.getAsJsonObject());
            if (!unknown.isEmpty()) {
                LOGGER.warn("research_lib: research_node {} has unknown key(s) {} - ignored", id, unknown);
            }
        }
        return NodeFormat.toInternal(json);
    }
}
