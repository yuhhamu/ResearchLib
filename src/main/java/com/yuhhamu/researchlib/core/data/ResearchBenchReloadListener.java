package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class ResearchBenchReloadListener extends AbstractCodecReloadListener<ResearchBench> {
    public ResearchBenchReloadListener() {
        super(ResearchBench.CODEC, "research_bench", "research benches");
    }

    @Override
    protected void beforeApply() {
        ScriptDefinitions.ensureCollected();
    }

    @Override
    protected boolean mergeFields() {
        return true;
    }

    @Override
    protected Map<ResourceLocation, JsonElement> builtinEntries() {
        return ScriptedContent.benches();
    }

    @Override
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return ScriptDefinitions.current().benches();
    }
}
