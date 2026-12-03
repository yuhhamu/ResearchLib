package com.yuhhamu.researchlib.core.unlock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Type-id -&gt; Codec registry for {@link ResearchUnlockEffect} implementations (design doc §6.2).
 * A lightweight static map (rather than a full Forge {@code IForgeRegistry}) is sufficient
 * because unlock effect types are resolved purely server-side while parsing {@code research_node}
 * JSON and never need to be synced to the client as a registry in their own right.
 *
 * <p>Dependent mods register their own effect types with {@link #register(ResourceLocation, Codec)}
 * during mod construction, mirroring {@code ResearchEffects.register(id, codec)} from the design
 * doc.</p>
 */
public final class ResearchUnlockEffects {

    private static final Map<ResourceLocation, UnlockEffectType<?>> TYPES = new ConcurrentHashMap<>();

    private static final Codec<UnlockEffectType<?>> TYPE_CODEC = ResourceLocation.CODEC.comapFlatMap(
            id -> {
                UnlockEffectType<?> type = TYPES.get(id);
                return type != null ? DataResult.success(type) : DataResult.error(() -> "Unknown research_lib unlock effect type: " + id);
            },
            UnlockEffectType::id
    );

    /** Dispatch codec used by {@code ResearchNode}'s "unlocks" array (§6.2). */
    public static final Codec<ResearchUnlockEffect> CODEC = TYPE_CODEC.dispatch(
            "type",
            ResearchUnlockEffect::type,
            UnlockEffectType::codec
    );

    /** Every registered type id (§97: ProbeJS typings). */
    public static java.util.Set<ResourceLocation> typeIds() {
        return java.util.Set.copyOf(TYPES.keySet());
    }

    public static <T extends ResearchUnlockEffect> UnlockEffectType<T> register(ResourceLocation id, Codec<T> codec) {
        UnlockEffectType<T> type = new UnlockEffectType<>(id, codec);
        UnlockEffectType<?> existing = TYPES.putIfAbsent(id, type);
        if (existing != null) {
            throw new IllegalStateException("Duplicate ResearchUnlockEffect type: " + id);
        }
        return type;
    }

    private ResearchUnlockEffects() {
    }
}
