package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Client-side handler for {@link com.yuhhamu.researchlib.network.NodeUnlockToastPacket} (design
 * doc §15.3).
 */
public final class ClientToastHandler {

    public static void showNodeUnlockToast(ResourceLocation nodeId) {
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(nodeId);
        if (node == null) {
            // Defensive: the tree sync hasn't arrived yet, or the node was excluded from client
            // sync (§13.2/§13.4/§13.8/§13.10 - cycle-excluded or belongs to a disabled tree). Either
            // way there is nothing sensible to show; the S2C ordering between SyncProgressPacket/
            // TreeSyncPacket/this packet is not itself guaranteed, so this is expected, not an error.
            return;
        }
        Minecraft.getInstance().getToasts().addToast(
                new ResearchNodeUnlockToast(node.icon(), Component.translatable(node.title())));
    }

    private ClientToastHandler() {
    }
}
