package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class ResearchConversionReloadListener extends AbstractCodecReloadListener<ResearchConversion> {
    public ResearchConversionReloadListener() {
        super(ResearchConversion.CODEC, "research_conversion", "research conversions");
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
        return ScriptedContent.conversions();
    }

    @Override
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return ScriptDefinitions.current().conversions();
    }

    @Override
    protected JsonElement toInternal(ResourceLocation id, JsonElement json) {
        if (json.isJsonObject() && !json.getAsJsonObject().has("input")) {
            com.google.gson.JsonObject copy = json.getAsJsonObject().deepCopy();
            copy.addProperty("input", id.toString());
            return copy;
        }
        return json;
    }
}
