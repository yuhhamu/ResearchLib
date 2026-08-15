package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * data/&lt;namespace&gt;/research_bench/&lt;id&gt;.json (design doc §6.12). Unlike
 * {@link ResearchLabTier}, a bench is bound to exactly one {@link ResearchConversion} (the "single
 * science pack only" restriction confirmed with the user, §6.12) rather than to every conversion
 * up to some tier ceiling - a bench has one physical slot, so there is exactly one thing it can
 * ever hold.
 */
public record ResearchBench(
        ResourceLocation block,
        ResourceLocation acceptedConversion
) {

    public static final Codec<ResearchBench> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(ResearchBench::block),
            ResourceLocation.CODEC.fieldOf("accepted_conversion").forGetter(ResearchBench::acceptedConversion)
    ).apply(instance, ResearchBench::new));
}
