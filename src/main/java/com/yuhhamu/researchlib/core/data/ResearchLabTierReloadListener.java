package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class ResearchLabTierReloadListener extends AbstractCodecReloadListener<ResearchLabTier> {
    public ResearchLabTierReloadListener() {
        super(ResearchLabTier.CODEC, "research_lab_tier", "research lab tiers");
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
        return ScriptedContent.labTiers();
    }

    @Override
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return ScriptDefinitions.current().labTiers();
    }
}
