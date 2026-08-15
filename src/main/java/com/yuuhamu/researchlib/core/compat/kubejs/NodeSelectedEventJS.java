package com.yuuhamu.researchlib.core.compat.kubejs;

import com.yuuhamu.researchlib.core.event.ResearchNodeSelectedEvent;
import dev.latvian.mods.kubejs.event.EventJS;

/**
 * {@link ResearchNodeSelectedEvent} wrapped for KubeJS scripts (design doc §15.5), following the
 * same pattern as {@link NodeUnlockedEventJS}.
 */
public class NodeSelectedEventJS extends EventJS {

    private final ResearchNodeSelectedEvent event;

    public NodeSelectedEventJS(ResearchNodeSelectedEvent event) {
        this.event = event;
    }

    /** The newly-selected research node's ID. */
    public String getNodeId() {
        return event.nodeId().toString();
    }

    /** The scope key (team/server-wide/individual UUID, design doc §6.5) that made the selection. */
    public String getScopeKey() {
        return event.scopeKey().toString();
    }
}
