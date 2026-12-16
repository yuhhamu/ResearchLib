package com.yuhhamu.researchlib.core.compat.sophisticated;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class SophCompacting {

    private static final Map<Object, ResourceLocation> RECIPES = Collections.synchronizedMap(new WeakHashMap<>());

    public static void record(@Nullable Object result, @Nullable ResourceLocation recipeId) {
        if (result != null && recipeId != null) {
            RECIPES.put(result, recipeId);
        }
    }

    @Nullable
    public static ResourceLocation recipeOf(@Nullable Object result) {
        return result == null ? null : RECIPES.get(result);
    }

    private SophCompacting() {
    }
}
