package com.yuhhamu.researchlib.core.unlock;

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

    /**
     * §71 (F-7, 2026-09-10): applied when {@code nodeId} reaches level {@code nodeLevel} (1-based).
     * A levelled node (design doc §71, {@code levels}) calls this once per level completed, so an
     * effect whose strength depends on the level can recompute itself here.
     *
     * <p><b>The default deliberately preserves pre-§71 behaviour</b>: it delegates to
     * {@link #apply} only at level 1 and does nothing on subsequent levels. Effects written before
     * F-7 (including third-party ones registered through
     * {@link ResearchUnlockEffects#register}) are one-shot by nature - granting an item, firing an
     * event - so re-running them on every level of an infinite research would be a behaviour change
     * nobody asked for. An effect that <em>wants</em> to scale overrides this method; see
     * {@link AttributeBonusEffect} for the built-in example, and {@link PlayerLevelEffect} for the
     * extra hook that lets such an effect be re-applied to a player on login/respawn.</p>
     *
     * @param nodeLevel the level just reached; always {@code 1} for a node without {@code levels}
     */
    default void applyAtLevel(ServerLevel level, UUID scopeKey, ResourceLocation nodeId, int nodeLevel) {
        if (nodeLevel <= 1) {
            apply(level, scopeKey, nodeId);
        }
    }

    UnlockEffectType<?> type();
}
