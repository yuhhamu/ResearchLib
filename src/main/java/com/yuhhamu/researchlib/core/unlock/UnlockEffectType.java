package com.yuhhamu.researchlib.core.unlock;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

/** A registered "type id -> Codec" pair for a {@link ResearchUnlockEffect} implementation. */
public record UnlockEffectType<T extends ResearchUnlockEffect>(ResourceLocation id, Codec<T> codec) {
}
