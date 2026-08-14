package com.yuuhamu.researchlib.core.unlock;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/**
 * A single unlock effect attached to a research node (design doc §6.2). Implementations are
 * data-driven via {@link UnlockEffectType} and applied server-side exactly once, the moment the
 * owning node becomes unlocked.
 */
public interface ResearchUnlockEffect {

    /**
     * @param level    the overworld server level the progress store is attached to (§6.9)
     * @param scopeKey the scope (team / server-wide / player) UUID that unlocked the node
     * @param nodeId   the id of the node that was unlocked
     */
    void apply(ServerLevel level, UUID scopeKey, ResourceLocation nodeId);

    UnlockEffectType<?> type();
}
