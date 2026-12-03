package com.yuhhamu.researchlib.core.unlock;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;

/**
 * §71 (F-7): converges every {@link PlayerLevelEffect} carried by a player onto the current state of
 * their scope's research.
 *
 * <p>A level-scaled, player-carried bonus is push state, in exactly the way §52.5 found the vanilla
 * recipe book to be: nothing about "the player has +15% movement speed" is re-derived by the game
 * each tick, so every event that can invalidate it has to converge it again. The convergence is a
 * single idempotent sweep - for each loaded node, work out the level that node currently holds for
 * this player's scope (0 = not unlocked / tree disabled / revoked) and hand it to every
 * {@link PlayerLevelEffect} the node declares. Because {@link PlayerLevelEffect#applyToPlayer} is
 * required to compute from the level rather than accumulate, running the sweep more often than
 * strictly necessary is always safe.</p>
 *
 * <p>Drivers ({@code ModEventHandler}): player login, respawn (a respawned {@code ServerPlayer} is a
 * new entity and does not inherit permanent attribute modifiers), datapack sync / {@code /reload}
 * (the numbers themselves may have changed), a node unlock or level-up, and a revoke.</p>
 */
public final class ResearchLevelEffects {

    /** Re-establishes every level-scaled effect for one player, from that player's own scope. */
    public static void resyncPlayer(ServerPlayer player) {
        if (player.getServer() == null) {
            return;
        }
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        for (Map.Entry<ResourceLocation, ResearchNode> entry : ResearchDataManager.nodes().entrySet()) {
            ResourceLocation nodeId = entry.getKey();
            ResearchNode node = entry.getValue();
            int level = currentLevel(overworld, progress, nodeId, node);
            for (ResearchUnlockEffect effect : node.unlocks()) {
                if (effect instanceof PlayerLevelEffect levelEffect) {
                    levelEffect.applyToPlayer(player, nodeId, level);
                }
            }
        }
    }

    /** Re-establishes every level-scaled effect for every online player of {@code scopeKey}. */
    public static void resyncScope(ServerLevel overworld, UUID scopeKey) {
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            if (scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                resyncPlayer(player);
            }
        }
    }

    /**
     * The level {@code nodeId} currently holds for this scope: {@code 0} when it is not unlocked, or
     * belongs to a tree that is currently disabled (§13.4 - a disabled tree's nodes are treated as
     * not existing, so their bonuses must come off too); {@code 1} for an unlocked node without
     * {@code levels}; and the completed level count for a levelled one.
     */
    private static int currentLevel(ServerLevel overworld, ScopeProgress progress, ResourceLocation nodeId, ResearchNode node) {
        if (!progress.unlockedNodes().contains(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return 0;
        }
        return node.isLevelled() ? Math.max(1, progress.getCompletedLevels(nodeId)) : 1;
    }

    private ResearchLevelEffects() {
    }
}
