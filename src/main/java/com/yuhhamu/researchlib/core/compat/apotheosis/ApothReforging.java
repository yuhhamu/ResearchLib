package com.yuhhamu.researchlib.core.compat.apotheosis;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/** Carries the reforging recipe the table last looked up to the menu that asked for it. */
public final class ApothReforging {

    private static final ThreadLocal<ResourceLocation> LAST = new ThreadLocal<>();

    public static void found(@Nullable ResourceLocation recipeId) {
        LAST.set(recipeId);
    }

    @Nullable
    public static ResourceLocation take() {
        ResourceLocation id = LAST.get();
        LAST.remove();
        return id;
    }

    private ApothReforging() {
    }
}
