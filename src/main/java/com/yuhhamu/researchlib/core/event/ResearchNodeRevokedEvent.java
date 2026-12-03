package com.yuhhamu.researchlib.core.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * §63 (2026-09-08): the exact counterpart of {@link ResearchNodeUnlockedEvent} - fired once,
 * server-side, whenever a research node that <em>was</em> unlocked for a scope is taken back
 * ({@code /research revoke}, or the creative-only "再ロック" button, both of which funnel through
 * {@code ResearchProgressStore#adminRevoke}).
 *
 * <p>Exists for the same reason the unlocked event does: the gate that actually stops crafting is
 * the player's vanilla recipe book ({@code doLimitedCrafting}, §12.4), and that is push-state -
 * removing the node from the unlocked set changes nothing on its own until something re-runs
 * {@code VanillaRecipeLockSync#syncPlayer}. {@code ModEventHandler} subscribes to this event and
 * does exactly that, mirroring its {@code onResearchNodeUnlocked} handler, so a revoke converges
 * the recipe book just as reliably as an unlock does. The other lock kinds (element/action/brewing)
 * are evaluated live against progress on each event and need no push.
 *
 * <p>Not {@code Cancelable} (same policy as {@link ResearchNodeUnlockedEvent}): this notifies of a
 * decision already taken, it does not ask for permission. Note that {@code unlocks} effects granted
 * when the node was first unlocked are <b>not</b> rolled back (§15.2) - subscribers must not assume
 * the world is back in its pre-unlock state, only that the node no longer counts as unlocked.
 */
public class ResearchNodeRevokedEvent extends Event {

    private final ServerLevel level;
    private final UUID scopeKey;
    private final ResourceLocation nodeId;

    public ResearchNodeRevokedEvent(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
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
