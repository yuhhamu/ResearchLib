package com.yuuhamu.researchlib.core.trigger;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

/** A registered "type id -> Codec" pair for a {@link ResearchTriggerCondition} implementation. */
public record TriggerConditionType<T extends ResearchTriggerCondition>(ResourceLocation id, Codec<T> codec) {
}
