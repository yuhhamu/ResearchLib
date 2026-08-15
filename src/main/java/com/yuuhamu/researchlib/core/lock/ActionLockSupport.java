package com.yuuhamu.researchlib.core.lock;

import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/**
 * Public decision point for {@code research_lib:action} locks (design doc §14.4/§14.8). Mirrors
 * {@link ElementLockSupport}'s OR-across-revealers shape: an action id never declared in any node's
 * {@code locks} is always unlocked (untracked = always allowed, §12.1's opt-in principle).
 */
public final class ActionLockSupport {

    public static boolean isActionLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation actionId) {
        if (!ResearchActionIndex.isActionGated(actionId)) {
            return false;
        }
        for (ResourceLocation nodeId : ResearchActionIndex.actionRevealersFor(actionId)) {
            if (ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                return false;
            }
        }
        return true;
    }

    private ActionLockSupport() {
    }
}
