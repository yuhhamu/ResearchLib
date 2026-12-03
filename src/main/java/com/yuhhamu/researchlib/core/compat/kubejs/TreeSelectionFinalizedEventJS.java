package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.yuhhamu.researchlib.core.event.ResearchTreeSelectionFinalizedEvent;
import dev.latvian.mods.kubejs.event.EventJS;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@link ResearchTreeSelectionFinalizedEvent} wrapped for KubeJS scripts (design doc §15.5),
 * following the same pattern as {@link NodeUnlockedEventJS}. See that Java event class's Javadoc
 * for the 2026-08-15 note on when this currently fires (server startup, pending §13.5).
 */
@Info("The research trees of this world were decided.")
public class TreeSelectionFinalizedEventJS extends EventJS {

    private final ResearchTreeSelectionFinalizedEvent event;

    public TreeSelectionFinalizedEventJS(ResearchTreeSelectionFinalizedEvent event) {
        this.event = event;
    }

    /** Every registered research tree ID mapped to whether it ended up enabled, as string keys. */
    @Info("Every tree id, mapped to whether it is enabled.")
    public Map<String, Boolean> getResolvedTrees() {
        Map<String, Boolean> result = new LinkedHashMap<>();
        event.resolvedTreeStates().forEach((id, enabled) -> result.put(id.toString(), enabled));
        return result;
    }

    /** Convenience: whether {@code treeId} ended up enabled (false if unknown/unregistered/unparseable). */
    @Info("Whether this tree is enabled (false if unknown).")
    public boolean isTreeEnabled(String treeId) {
        ResourceLocation id = ResourceLocation.tryParse(treeId);
        if (id == null) {
            return false;
        }
        return Boolean.TRUE.equals(event.resolvedTreeStates().get(id));
    }
}
