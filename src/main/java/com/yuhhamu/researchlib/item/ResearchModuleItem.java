package com.yuhhamu.researchlib.item;

import com.yuhhamu.researchlib.core.module.ResearchModuleEffect;
import com.yuhhamu.researchlib.core.module.ResearchModuleEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** A speed/productivity/efficiency module item (design doc §7.3). */
public class ResearchModuleItem extends Item {

    private final ResourceLocation moduleType;
    private final int tier;

    public ResearchModuleItem(ResourceLocation moduleType, int tier, Properties properties) {
        super(properties);
        this.moduleType = moduleType;
        this.tier = tier;
    }

    public ResourceLocation moduleType() {
        return moduleType;
    }

    public int tier() {
        return tier;
    }

    public ResearchModuleEffect effect() {
        return ResearchModuleEffects.get(moduleType);
    }
}
