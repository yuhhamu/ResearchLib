package com.yuuhamu.researchlib.core.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Fired server-side whenever a scope's currently-selected research node changes to a non-null
 * value (design doc §15.5): either a player explicitly selecting a node (accepted
 * {@code SelectNodePacket}), or the queue auto-advancing into a new selection after the previous
 * selection unlocked (§6.4). Deliberately does <b>not</b> fire when the selection is cleared to
 * "none" ({@code ResearchProgressStore#clearSelection}) - this event answers "which node is now
 * selected", not "did the selection slot change at all".
 *
 * <p>Not {@code Cancelable} (same policy as {@link ResearchNodeUnlockedEvent}): this notifies of a
 * state change that has already taken effect, it is not a gate other mods can veto.</p>
 */
public class ResearchNodeSelectedEvent extends Event {

    private final ServerLevel level;
    private final UUID scopeKey;
    private final ResourceLocation nodeId;

    public ResearchNodeSelectedEvent(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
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

    /** The newly-selected node's ID. Never {@code null} - see class Javadoc. */
    public ResourceLocation nodeId() {
        return nodeId;
    }
}
