package com.yuhhamu.researchlib.core.compat.ftbquests;

import dev.ftb.mods.ftblibrary.icon.Icon;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.util.regex.Pattern;

/** Node id parsing and display helpers shared by the FTB Quests task and reward. */
final class NodeDisplay {

    static final Pattern NODE_PATTERN = Pattern.compile("^\\s*(([a-z0-9_.-]+:)?[a-z0-9_./-]+)?\\s*$");

    static ResourceLocation parse(String node) {
        return node.isEmpty() ? null : ResourceLocation.tryParse(node);
    }

    static Component name(String node) {
        ResourceLocation id = parse(node);
        Component name = id != null && FMLEnvironment.dist.isClient() ? NodeDisplayClient.name(id) : null;
        return name != null ? name : Component.literal(node.isEmpty() ? "?" : node);
    }

    static Icon icon(String node, Icon fallback) {
        ResourceLocation id = parse(node);
        Icon icon = id != null && FMLEnvironment.dist.isClient() ? NodeDisplayClient.icon(id) : null;
        return icon != null ? icon : fallback;
    }

    private NodeDisplay() {
    }
}
