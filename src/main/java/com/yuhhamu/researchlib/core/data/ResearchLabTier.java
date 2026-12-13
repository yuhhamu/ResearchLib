package com.yuhhamu.researchlib.core.data ;

import com.mojang.serialization.Codec ;
import com.mojang.serialization.codecs.RecordCodecBuilder ;
import net.minecraft.resources.ResourceLocation ;

/** data/<namespace>/research_lab_tier/<id>.json (design doc §7.5). */
public record ResearchLabTier(
        ResourceLocation block,
        int moduleSlots,
        int maxModuleTier,
        long basePowerUsagePerTick,
        long powerCapacity,
        int maxInputSciencePackTier,
        long redstoneFePerTick,
        int redstoneBurnTicks,
        PackSlotLayout packSlots
) {

    public ResearchLabTier(ResourceLocation block, int moduleSlots, int maxModuleTier, long basePowerUsagePerTick,
                           long powerCapacity, int maxInputSciencePackTier, long redstoneFePerTick, int redstoneBurnTicks) {
        this(block, moduleSlots, maxModuleTier, basePowerUsagePerTick, powerCapacity, maxInputSciencePackTier,
                redstoneFePerTick, redstoneBurnTicks, PackSlotLayout.DEDICATED_LAYOUT);
    }

    public static final long DEFAULT_REDSTONE_FE_PER_TICK = 20L ;
    public static final int DEFAULT_REDSTONE_BURN_TICKS = 200 ;

    public static final Codec<ResearchLabTier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(ResearchLabTier::block),
            Codec.INT.fieldOf("module_slots").forGetter(ResearchLabTier::moduleSlots),
            Codec.INT.fieldOf("max_module_tier").forGetter(ResearchLabTier::maxModuleTier),
            Codec.LONG.fieldOf("base_power_usage_per_tick").forGetter(ResearchLabTier::basePowerUsagePerTick),
            Codec.LONG.fieldOf("power_capacity").forGetter(ResearchLabTier::powerCapacity),
            Codec.INT.fieldOf("max_input_science_pack_tier").forGetter(ResearchLabTier::maxInputSciencePackTier),
            Codec.LONG.optionalFieldOf("redstone_fe_per_tick", DEFAULT_REDSTONE_FE_PER_TICK).forGetter(ResearchLabTier::redstoneFePerTick),
            Codec.INT.optionalFieldOf("redstone_burn_ticks", DEFAULT_REDSTONE_BURN_TICKS).forGetter(ResearchLabTier::redstoneBurnTicks),
            StrictOptionalFieldCodec.withDefault(PackSlotLayout.CODEC, "pack_slots", PackSlotLayout.DEDICATED_LAYOUT).forGetter(ResearchLabTier::packSlots)
    ).apply(instance, ResearchLabTier::new)) ;
}