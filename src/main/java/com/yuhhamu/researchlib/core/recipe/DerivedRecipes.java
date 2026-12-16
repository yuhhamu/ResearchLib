package com.yuhhamu.researchlib.core.recipe;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

public final class DerivedRecipes {

    private static final List<Function<ResourceLocation, ResourceLocation>> SOURCES = new CopyOnWriteArrayList<>();

    public static void register(Function<ResourceLocation, ResourceLocation> sourceOf) {
        SOURCES.add(sourceOf);
    }

    @Nullable
    public static ResourceLocation sourceOf(ResourceLocation recipeId) {
        for (Function<ResourceLocation, ResourceLocation> source : SOURCES) {
            ResourceLocation id = source.apply(recipeId);
            if (id != null && !id.equals(recipeId)) {
                return id;
            }
        }
        return null;
    }

    public static boolean any() {
        return !SOURCES.isEmpty();
    }

    private DerivedRecipes() {
    }
}
