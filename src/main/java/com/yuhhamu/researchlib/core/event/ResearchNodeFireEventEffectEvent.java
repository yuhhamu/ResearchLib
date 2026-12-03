package com.yuhhamu.researchlib.core.event;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/** Fired by the built-in {@code research_lib:fire_event} unlock effect (design doc §6.2). */
public class ResearchNodeFireEventEffectEvent extends Event {

    private final ServerLevel level;
    private final UUID scopeKey;
    private final ResourceLocation nodeId;
    private final JsonElement data;

    public ResearchNodeFireEventEffectEvent(ServerLevel level, UUID scopeKey, ResourceLocation nodeId, JsonElement data) {
        this.level = level;
        this.scopeKey = scopeKey;
        this.nodeId = nodeId;
        this.data = data;
    }

    public ServerLevel level() {
        return level;
    }

    public UUID scopeKey() {
        return scopeKey;
    }

    public ResourceLocation nodeId() {
        return nodeId;
    }

    public JsonElement data() {
        return data;
    }
}
