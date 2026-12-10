package com.yuhhamu.researchlib.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ResearchLibCommonConfig {

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue DISABLE_DEFAULT_RECIPES;
    private static final ForgeConfigSpec.BooleanValue DISABLE_DEFAULT_ITEMS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("ResearchLib's own recipes and items. Turn them off when a modpack brings its own.").push("defaults");
        DISABLE_DEFAULT_RECIPES = builder
                .comment("true = remove every recipe ResearchLib adds (science packs, modules, Research Bench, Research Lab). Add your own recipes with a datapack or KubeJS. Takes effect on /reload or the next world load.")
                .define("disable_default_recipes", false);
        DISABLE_DEFAULT_ITEMS = builder
                .comment("true = hide ResearchLib's items (science packs, modules, Research Bench, Research Lab) from the creative tab and JEI, and remove their recipes. The Research Bench and Research Lab can no longer be placed, opened or run. Items already in a world stay but do nothing. Restart the game after changing this.")
                .define("disable_default_items", false);
        builder.pop();

        SPEC = builder.build();
    }

    public static boolean defaultRecipesDisabled() {
        return SPEC.isLoaded() && (DISABLE_DEFAULT_RECIPES.get() || DISABLE_DEFAULT_ITEMS.get());
    }

    public static boolean defaultItemsDisabled() {
        return SPEC.isLoaded() && DISABLE_DEFAULT_ITEMS.get();
    }

    private ResearchLibCommonConfig() {
    }
}
