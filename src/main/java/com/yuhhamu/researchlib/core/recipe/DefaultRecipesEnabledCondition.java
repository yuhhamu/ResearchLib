package com.yuhhamu.researchlib.core.recipe;

import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

public final class DefaultRecipesEnabledCondition implements ICondition {

    public static final ResourceLocation ID = new ResourceLocation(ResearchLib.MODID, "default_recipes_enabled");
    public static final DefaultRecipesEnabledCondition INSTANCE = new DefaultRecipesEnabledCondition();

    private DefaultRecipesEnabledCondition() {
    }

    @Override
    public ResourceLocation getID() {
        return ID;
    }

    @Override
    public boolean test(IContext context) {
        return !ResearchLibCommonConfig.defaultRecipesDisabled();
    }

    public static final class Serializer implements IConditionSerializer<DefaultRecipesEnabledCondition> {

        public static final Serializer INSTANCE = new Serializer();

        private Serializer() {
        }

        @Override
        public void write(JsonObject json, DefaultRecipesEnabledCondition value) {
        }

        @Override
        public DefaultRecipesEnabledCondition read(JsonObject json) {
            return DefaultRecipesEnabledCondition.INSTANCE;
        }

        @Override
        public ResourceLocation getID() {
            return ID;
        }
    }
}
