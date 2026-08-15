package com.yuuhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

/** A registered "type id -> Codec" pair for a {@link LockTarget} implementation (design doc §14.2). */
public record LockTargetType<T extends LockTarget>(ResourceLocation id, Codec<T> codec) {
}
