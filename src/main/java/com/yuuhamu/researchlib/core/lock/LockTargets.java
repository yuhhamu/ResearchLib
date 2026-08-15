package com.yuuhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Type-id -&gt; Codec registry for {@link LockTarget} implementations (design doc §14.2), mirroring
 * {@code ResearchUnlockEffects}/{@code ResearchTriggerConditions}. Dependent mods register their
 * own lock target types with {@link #register(ResourceLocation, Codec)} during mod construction.
 */
public final class LockTargets {

    private static final Map<ResourceLocation, LockTargetType<?>> TYPES = new ConcurrentHashMap<>();

    private static final Codec<LockTargetType<?>> TYPE_CODEC = ResourceLocation.CODEC.comapFlatMap(
            id -> {
                LockTargetType<?> type = TYPES.get(id);
                return type != null ? DataResult.success(type) : DataResult.error(() -> "Unknown research_lib lock target type: " + id);
            },
            LockTargetType::id
    );

    /** Dispatch codec used by {@code ResearchNode}'s "locks"/"reveals" arrays (§14.2). */
    public static final Codec<LockTarget> CODEC = TYPE_CODEC.dispatch(
            "type",
            LockTarget::type,
            LockTargetType::codec
    );

    public static <T extends LockTarget> LockTargetType<T> register(ResourceLocation id, Codec<T> codec) {
        LockTargetType<T> type = new LockTargetType<>(id, codec);
        LockTargetType<?> existing = TYPES.putIfAbsent(id, type);
        if (existing != null) {
            throw new IllegalStateException("Duplicate LockTarget type: " + id);
        }
        return type;
    }

    private LockTargets() {
    }
}
