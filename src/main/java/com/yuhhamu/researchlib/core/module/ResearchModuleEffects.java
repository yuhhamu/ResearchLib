package com.yuhhamu.researchlib.core.module;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Type-id -&gt; {@link ResearchModuleEffect} registry (design doc §7.3/§7.6). Other mods add their
 * own module types with {@code ResearchModuleEffects.register(id, formula)}.
 */
public final class ResearchModuleEffects {

    private static final Map<ResourceLocation, ResearchModuleEffect> TYPES = new ConcurrentHashMap<>();

    public static void register(ResourceLocation id, ResearchModuleEffect formula) {
        ResearchModuleEffect existing = TYPES.putIfAbsent(id, formula);
        if (existing != null) {
            throw new IllegalStateException("Duplicate ResearchModuleEffect type: " + id);
        }
    }

    public static ResearchModuleEffect get(ResourceLocation id) {
        return TYPES.get(id);
    }

    private ResearchModuleEffects() {
    }
}
