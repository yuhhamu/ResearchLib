package com.yuuhamu.researchlib.core.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Fired once, server-side, whenever a research node becomes unlocked for a scope, regardless of
 * which {@code ResearchUnlockEffect}s (if any) it declares. Other mods can subscribe to this to
 * hook research completion generically (design doc §3 "他Mod向けJava API・イベント").
 */
public class ResearchNodeUnlockedEvent extends Event {

    private final ServerLevel level;
    private final UUID scopeKey;
    private final ResourceLocation nodeId;

    public ResearchNodeUnlockedEvent(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
        this.level = level;
        this.scopeKey = scopeKey;
        this.nodeId = nodeId;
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
}
