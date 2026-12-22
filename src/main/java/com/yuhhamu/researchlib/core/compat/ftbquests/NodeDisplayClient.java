package com.yuhhamu.researchlib.core.compat.ftbquests;

import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Reads the client's synced research tree; only reached on a physical client. */
final class NodeDisplayClient {

    static Component name(ResourceLocation id) {
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(id);
        return node == null ? null : Component.translatable(node.title());
    }

    static Icon icon(ResourceLocation id) {
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(id);
        return node == null ? null : ItemIcon.getItemIcon(BuiltInRegistries.ITEM.get(node.icon()));
    }

    private NodeDisplayClient() {
    }
}
