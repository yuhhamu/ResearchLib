package com.yuhhamu.researchlib.core.compat.kubejs;

import com.yuhhamu.researchlib.core.event.ResearchQueueChangedEvent;
import dev.latvian.mods.kubejs.event.EventJS;

import java.util.List;

/**
 * {@link ResearchQueueChangedEvent} wrapped for KubeJS scripts (design doc §15.5), following the
 * same pattern as {@link NodeUnlockedEventJS}.
 */
public class QueueChangedEventJS extends EventJS {

    private final ResearchQueueChangedEvent event;

    public QueueChangedEventJS(ResearchQueueChangedEvent event) {
        this.event = event;
    }

    /** The scope key (team/server-wide/individual UUID, design doc §6.5) whose queue changed. */
    public String getScopeKey() {
        return event.scopeKey().toString();
    }

    /** The queue's contents after the change, front-to-back, as string IDs. */
    public List<String> getQueue() {
        return event.queue().stream().map(Object::toString).toList();
    }
}
