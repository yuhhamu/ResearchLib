package com.yuhhamu.researchlib.core.spec;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ScriptedContent {

    private static final Map<ResourceLocation, JsonElement> LAB_TIERS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, JsonElement> BENCHES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, JsonElement> CONVERSIONS = new LinkedHashMap<>();

    public static synchronized void putLabTier(ResourceLocation id, JsonObject json) {
        LAB_TIERS.put(id, json.deepCopy());
    }

    public static synchronized void putBench(ResourceLocation id, JsonObject json) {
        BENCHES.put(id, json.deepCopy());
    }

    public static synchronized void putConversion(ResourceLocation id, JsonObject json) {
        CONVERSIONS.put(id, json.deepCopy());
    }

    public static synchronized Map<ResourceLocation, JsonElement> labTiers() {
        return Map.copyOf(LAB_TIERS);
    }

    public static synchronized Map<ResourceLocation, JsonElement> benches() {
        return Map.copyOf(BENCHES);
    }

    public static synchronized Map<ResourceLocation, JsonElement> conversions() {
        return Map.copyOf(CONVERSIONS);
    }

    private ScriptedContent() {
    }
}
