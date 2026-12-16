package com.yuhhamu.researchlib.core.compat.enderio;

import com.yuhhamu.researchlib.core.recipe.DerivedRecipes;
import net.minecraft.resources.ResourceLocation;

public final class EnderIORecipes {

    private static final String PREFIX = "smelting/";

    public static void register() {
        DerivedRecipes.register(EnderIORecipes::sourceOf);
    }

    private static ResourceLocation sourceOf(ResourceLocation id) {
        if (!"enderio".equals(id.getNamespace()) || !id.getPath().startsWith(PREFIX)) {
            return null;
        }
        String rest = id.getPath().substring(PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return null;
        }
        return ResourceLocation.tryBuild(rest.substring(0, slash), rest.substring(slash + 1));
    }

    private EnderIORecipes() {
    }
}
