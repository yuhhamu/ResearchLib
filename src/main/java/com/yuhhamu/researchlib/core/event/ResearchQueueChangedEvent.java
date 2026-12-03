package com.yuhhamu.researchlib.core.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.List;
import java.util.UUID;

/**
 * Fired server-side whenever a scope's research queue (design doc §6.4) actually changes: an
 * entry is appended ({@code EnqueueNodePacket}), removed ({@code DequeueNodePacket}), the whole
 * queue is drag-reordered ({@code ReorderQueuePacket}), or the front entry is popped/consumed as
 * the selection auto-advances after an unlock (§6.4/§6.3 - including the case where the popped
 * entry referenced a node the current datapack no longer defines, §6.11, and is silently skipped
 * rather than selected). Not fired for no-op calls that don't actually mutate the queue (e.g.
 * enqueueing a node already present, dequeueing one that wasn't there, or a reorder whose
 * argument doesn't contain the same element set - see {@code ResearchProgressStore}).
 *
 * <p>Carries a defensive copy of the queue's contents <em>after</em> the change, front-to-back, so
 * listeners don't need a separate query call and can't accidentally mutate the live list.</p>
 *
 * <p>Not {@code Cancelable} (same policy as {@link ResearchNodeUnlockedEvent}).</p>
 */
public class ResearchQueueChangedEvent extends Event {

    private final ServerLevel level;
    private final UUID scopeKey;
    private final List<ResourceLocation> queue;

    public ResearchQueueChangedEvent(ServerLevel level, UUID scopeKey, List<ResourceLocation> queue) {
        this.level = level;
        this.scopeKey = scopeKey;
        this.queue = List.copyOf(queue);
    }

    public ServerLevel level() {
        return level;
    }

    public UUID scopeKey() {
        return scopeKey;
    }

    /** Immutable snapshot of the queue's contents after the change, front-to-back. */
    public List<ResourceLocation> queue() {
        return queue;
    }
}
