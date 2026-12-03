package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Optional;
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
        // §99: null scope = an actor nobody can name (policy: locked while gated).
        if (scopeKey == null) {
            return true;
        }
        for (ResourceLocation nodeId : ResearchActionIndex.actionRevealersFor(actionId)) {
            if (ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                return false;
            }
        }
        return true;
    }

    /**
     * §62 (2026-09-08, ユーザー要望「{行動名}は{ノード名}によってロックされています」): the action-bar
     * notice shown when a locked action is cancelled. Both halves stay as {@link Component}s built
     * from translation keys and are resolved on the receiving client (§12's i18n rule - never
     * {@code getString()} a translatable on the server), so a Japanese client sees Japanese and an
     * English one English from the same server-side call.
     *
     * <p>Falls back to the historical generic {@code research_lib.action.locked} line when no
     * blocking node can be named - a data inconsistency (gated with no revealer at all), or a Tier2
     * (§14.8) action id whose only revealers are somehow already unlocked.</p>
     */
    public static Component lockedMessage(ServerLevel overworld, UUID scopeKey, ResourceLocation actionId) {
        Optional<ResearchNode> blocking = primaryBlockingNode(overworld, scopeKey, actionId);
        if (blocking.isEmpty()) {
            return Component.translatable("research_lib.action.locked");
        }
        return Component.translatable("research_lib.action.locked_by",
                actionDisplayName(actionId),
                Component.translatable(blocking.get().display().title()));
    }

    /**
     * The display name of an action id. The five Tier1 built-ins (§14.4) live under
     * {@code gui.research_lib.action_name.<path>} - the same keys the §28.4 lock-status tool
     * already uses client-side, deliberately reused rather than duplicated. A Tier2 (§14.8) action
     * id from another namespace looks for
     * {@code gui.research_lib.action_name.<namespace>.<path>} (namespaced so two packs cannot
     * collide on a bare path), and when no such key is present in the client's language the raw
     * {@code namespace:path} id is shown instead - that is exactly what
     * {@code Component.translatableWithFallback(String, String)} does, verified to exist in
     * 1.20.1 via {@code diagnostics_verifyMixinTarget} on {@code net.minecraft.network.chat.Component}.
     */
    public static Component actionDisplayName(ResourceLocation actionId) {
        String key = ResearchLib.MODID.equals(actionId.getNamespace())
                ? "gui.research_lib.action_name." + actionId.getPath()
                : "gui.research_lib.action_name." + actionId.getNamespace() + "." + actionId.getPath();
        return Component.translatableWithFallback(key, actionId.toString());
    }

    /**
     * Picks the single node to name as "the research that would unlock this". Locks are
     * OR-across-revealers (unlocking <em>any</em> revealer releases the action), so naming one node
     * is not a half-truth - it is a complete instruction. Among the still-locked revealers, a node
     * whose own {@code prerequisites} are already satisfied wins, because that is a research the
     * player can actually start right now; only if none is reachable is the first (id-order, i.e.
     * the {@link ResearchActionIndex} rebuild order) still-locked revealer named, so the message
     * always points somewhere rather than degrading to the generic line.
     */
    private static Optional<ResearchNode> primaryBlockingNode(ServerLevel overworld, UUID scopeKey, ResourceLocation actionId) {
        List<ResourceLocation> revealers = ResearchActionIndex.actionRevealersFor(actionId);
        ResearchNode firstLocked = null;
        for (ResourceLocation nodeId : revealers) {
            ResearchNode node = ResearchDataManager.nodes().get(nodeId);
            if (node == null || ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                continue;
            }
            if (ResearchProgressStore.prerequisitesMet(overworld, scopeKey, nodeId)) {
                return Optional.of(node);
            }
            if (firstLocked == null) {
                firstLocked = node;
            }
        }
        return Optional.ofNullable(firstLocked);
    }

    private ActionLockSupport() {
    }
}
