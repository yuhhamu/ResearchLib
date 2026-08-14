package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** data/&lt;namespace&gt;/research_lab_tier/&lt;id&gt;.json (design doc §7.5). */
public record ResearchLabTier(
        ResourceLocation block,
        int moduleSlots,
        int maxModuleTier,
        long basePowerUsagePerTick,
        long powerCapacity,
        int maxInputSciencePackTier
) {

    public static final Codec<ResearchLabTier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(ResearchLabTier::block),
            Codec.INT.fieldOf("module_slots").forGetter(ResearchLabTier::moduleSlots),
            Codec.INT.fieldOf("max_module_tier").forGetter(ResearchLabTier::maxModuleTier),
            Codec.LONG.fieldOf("base_power_usage_per_tick").forGetter(ResearchLabTier::basePowerUsagePerTick),
            Codec.LONG.fieldOf("power_capacity").forGetter(ResearchLabTier::powerCapacity),
            Codec.INT.fieldOf("max_input_science_pack_tier").forGetter(ResearchLabTier::maxInputSciencePackTier)
    ).apply(instance, ResearchLabTier::new));
}
