package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.yuhhamu.researchlib.core.event.ResearchNodeSelectedEvent;
import dev.latvian.mods.kubejs.event.EventJS;

/**
 * {@link ResearchNodeSelectedEvent} wrapped for KubeJS scripts (design doc §15.5), following the
 * same pattern as {@link NodeUnlockedEventJS}.
 */
@Info("A research node was selected as the current research.")
public class NodeSelectedEventJS extends EventJS {

    private final ResearchNodeSelectedEvent event;

    public NodeSelectedEventJS(ResearchNodeSelectedEvent event) {
        this.event = event;
    }

    /** The newly-selected research node's ID. */
    @Info("Id of the selected node.")
    public String getNodeId() {
        return event.nodeId().toString();
    }

    /** The scope key (team/server-wide/individual UUID, design doc §6.5) that made the selection. */
    @Info("The scope that selected it.")
    public String getScopeKey() {
        return event.scopeKey().toString();
    }
}
