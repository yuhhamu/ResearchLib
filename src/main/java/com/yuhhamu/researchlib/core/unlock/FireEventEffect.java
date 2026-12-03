package com.yuhhamu.researchlib.core.unlock;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.event.ResearchNodeFireEventEffectEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;

import java.util.UUID;

/** Built-in unlock effect {@code research_lib:fire_event} (design doc §6.2). */
public record FireEventEffect(JsonElement data) implements ResearchUnlockEffect {

    private static final Codec<JsonElement> JSON_CODEC = Codec.PASSTHROUGH.xmap(
            dynamic -> dynamic.convert(JsonOps.INSTANCE).getValue(),
            json -> new Dynamic<>(JsonOps.INSTANCE, json)
    );

    public static final Codec<FireEventEffect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            JSON_CODEC.optionalFieldOf("data", JsonNull.INSTANCE).forGetter(FireEventEffect::data)
    ).apply(instance, FireEventEffect::new));

    public static final UnlockEffectType<FireEventEffect> TYPE =
            ResearchUnlockEffects.register(new ResourceLocation(ResearchLib.MODID, "fire_event"), CODEC);

    @Override
    public void apply(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
        MinecraftForge.EVENT_BUS.post(new ResearchNodeFireEventEffectEvent(level, scopeKey, nodeId, data));
    }

    @Override
    public UnlockEffectType<?> type() {
        return TYPE;
    }
}
