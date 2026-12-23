package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

/**
 * Client side answer for action locks on things the client decides by itself (movement). Built from the synced
 * reveal lists, like {@link ClientRecipeLockView}. The server still judges everything it can.
 */
public final class ClientActionLockView {

    public static boolean isLocked(ResourceLocation actionId) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return false;
        }
        boolean gated = false;
        for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
            for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
                if (reveal.kind() == TreeSyncPacket.RevealKind.ACTION && reveal.id().equals(actionId)) {
                    if (ClientResearchProgress.isUnlocked(node.id())) {
                        return false;
                    }
                    gated = true;
                }
            }
        }
        return gated;
    }

    private ClientActionLockView() {
    }
}
