package com.yuhhamu.researchlib.core.trigger;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Type-id -&gt; Codec registry for {@link ResearchTriggerCondition} implementations (design doc
 * §6.10), mirroring {@link com.yuhhamu.researchlib.core.unlock.ResearchUnlockEffects} exactly (a
 * lightweight static map rather than a full Forge {@code IForgeRegistry}, since trigger types are
 * resolved purely server-side while parsing {@code research_node} JSON).
 *
 * <p>Dependent mods register their own trigger types with {@link #register(ResourceLocation, Codec)}
 * during mod construction.</p>
 */
public final class ResearchTriggerConditions {

    private static final Map<ResourceLocation, TriggerConditionType<?>> TYPES = new ConcurrentHashMap<>();

    private static final Codec<TriggerConditionType<?>> TYPE_CODEC = ResourceLocation.CODEC.comapFlatMap(
            id -> {
                TriggerConditionType<?> type = TYPES.get(id);
                return type != null ? DataResult.success(type) : DataResult.error(() -> "Unknown research_lib trigger condition type: " + id);
            },
            TriggerConditionType::id
    );

    /** Dispatch codec used by {@code ResearchNode}'s "trigger" field (§6.10). */
    public static final Codec<ResearchTriggerCondition> CODEC = TYPE_CODEC.dispatch(
            "type",
            ResearchTriggerCondition::type,
            TriggerConditionType::codec
    );

    /** Every registered type id (§97: ProbeJS typings). */
    public static java.util.Set<ResourceLocation> typeIds() {
        return java.util.Set.copyOf(TYPES.keySet());
    }

    public static <T extends ResearchTriggerCondition> TriggerConditionType<T> register(ResourceLocation id, Codec<T> codec) {
        TriggerConditionType<T> type = new TriggerConditionType<>(id, codec);
        TriggerConditionType<?> existing = TYPES.putIfAbsent(id, type);
        if (existing != null) {
            throw new IllegalStateException("Duplicate ResearchTriggerCondition type: " + id);
        }
        return type;
    }

    private ResearchTriggerConditions() {
    }
}
