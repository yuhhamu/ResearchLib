package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.NodeFormat;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/research_tree/*.json} (§13.3). §96: files use the published format
 * ({@link NodeFormat#treeToInternal}); KubeJS-defined trees are merged in here.
 */
public final class ResearchTreeReloadListener extends AbstractCodecReloadListener<ResearchTree> {

    public ResearchTreeReloadListener() {
        super(ResearchTree.CODEC, "research_tree", "research trees");
    }

    @Override
    protected void beforeApply() {
        ScriptDefinitions.ensureCollected();
    }

    @Override
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return ScriptDefinitions.current().trees();
    }

    @Override
    protected Set<ResourceLocation> scriptRemovals() {
        return ScriptDefinitions.current().removedTrees();
    }

    @Override
    protected JsonElement toInternal(ResourceLocation id, JsonElement json) {
        return NodeFormat.treeToInternal(json);
    }
}
