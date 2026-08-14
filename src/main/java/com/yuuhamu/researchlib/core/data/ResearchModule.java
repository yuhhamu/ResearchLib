package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** data/&lt;namespace&gt;/research_module/&lt;id&gt;.json (design doc §7.3). */
public record ResearchModule(ResourceLocation type, int tier) {

    public static final Codec<ResearchModule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(ResearchModule::type),
            Codec.INT.fieldOf("tier").forGetter(ResearchModule::tier)
    ).apply(instance, ResearchModule::new));
}
