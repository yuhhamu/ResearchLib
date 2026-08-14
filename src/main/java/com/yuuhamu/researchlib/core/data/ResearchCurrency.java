package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** data/&lt;namespace&gt;/research_currency/&lt;id&gt;.json (design doc §6.2). */
public record ResearchCurrency(String displayName, ResourceLocation icon) {

    public static final Codec<ResearchCurrency> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("display_name").forGetter(ResearchCurrency::displayName),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ResearchCurrency::icon)
    ).apply(instance, ResearchCurrency::new));
}
