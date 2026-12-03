package com.yuhhamu.researchlib.core.unlock;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * §71 (F-7): the extension point for a {@link ResearchUnlockEffect} whose strength is a function of
 * a node's current research level and is carried by the <b>player</b> rather than by world state.
 *
 * <p>An effect like that cannot be "applied once and forgotten": the same bonus has to be
 * (re-)established every time a player who benefits from it appears - on login, on respawn, after a
 * datapack reload that changed the numbers, and when the node is revoked and the bonus must come
 * back off. {@link ResearchLevelEffects} drives all of those, calling
 * {@link #applyToPlayer(ServerPlayer, ResourceLocation, int)} with the node's <em>current</em>
 * level; implementations must therefore be <b>idempotent</b> (computing the state from
 * {@code level}, not accumulating onto whatever was there) and must treat {@code level == 0} as
 * "remove this bonus entirely".</p>
 *
 * <p>Third-party mods implement this alongside {@link ResearchUnlockEffect} and register the type
 * with {@link ResearchUnlockEffects#register} exactly as before - {@link ResearchLevelEffects}
 * discovers implementations by {@code instanceof}, with no separate registry to keep in sync.</p>
 */
public interface PlayerLevelEffect {

    /**
     * Brings {@code player}'s state for {@code nodeId} in line with {@code level}.
     *
     * @param level the node's currently completed level for this player's scope: {@code 0} when the
     *              node is not unlocked (or its tree is disabled, or it was revoked) - which must
     *              remove the bonus - {@code 1} for an unlocked non-levelled node, and the completed
     *              level count for a levelled one.
     */
    void applyToPlayer(ServerPlayer player, ResourceLocation nodeId, int level);
}
