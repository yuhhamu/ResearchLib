package com.yuhhamu.researchlib.core.compat.jade;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.client.ClientResearchProgress;
import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Client half of the Jade integration. Block locks ({@code research_lib:element}) are judged for the
 * viewing player from the synced research tree; machine recipe locks come from
 * {@link MachineLockDataProvider}.
 */
enum LockTooltipProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final Logger LOGGER = LogUtils.getLogger();

    private Map<ResourceLocation, List<ResourceLocation>> blockRevealers = Map.of();
    private int treeGeneration = -1;

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        appendBlockLock(tooltip, accessor);
        appendMachineLocks(tooltip, accessor.getServerData());
    }

    private void appendBlockLock(ITooltip tooltip, BlockAccessor accessor) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(accessor.getBlock());
        List<ResourceLocation> revealers = blockRevealers().get(blockId);
        if (revealers == null || revealers.stream().anyMatch(ClientResearchProgress::isUnlocked)) {
            return;
        }
        String title = "";
        for (ResourceLocation nodeId : revealers) {
            TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(nodeId);
            if (node == null) {
                continue;
            }
            if (!ClientResearchProgress.prerequisitesUnmet(nodeId)) {
                title = node.title();
                break;
            }
            if (title.isEmpty()) {
                title = node.title();
            }
        }
        add(tooltip, title.isEmpty()
                ? Component.translatable("research_lib.jade.block_locked")
                : Component.translatable("research_lib.jade.block_locked_by", Component.translatable(title)));
    }

    private void appendMachineLocks(ITooltip tooltip, CompoundTag data) {
        ListTag locks = data.getList(MachineLockDataProvider.LOCKS_KEY, Tag.TAG_STRING);
        for (int i = 0; i < locks.size(); i++) {
            String title = locks.getString(i);
            if (data.getBoolean(MachineLockDataProvider.UNKNOWN_OWNER_KEY)) {
                add(tooltip, Component.translatable("research_lib.jade.recipe_locked_no_owner"));
            } else if (title.isEmpty()) {
                add(tooltip, Component.translatable("research_lib.jade.recipe_locked"));
            } else {
                add(tooltip, Component.translatable("research_lib.jade.recipe_locked_by", Component.translatable(title)));
            }
        }
    }

    private static void add(ITooltip tooltip, Component line) {
        tooltip.add(IThemeHelper.get().danger(line));
    }

    private Map<ResourceLocation, List<ResourceLocation>> blockRevealers() {
        int generation = ClientResearchTreeData.generation();
        if (generation != treeGeneration) {
            Map<ResourceLocation, List<ResourceLocation>> next = new HashMap<>();
            for (TreeSyncPacket.NodeEntry node : ClientResearchTreeData.nodes()) {
                for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
                    if (reveal.kind() == TreeSyncPacket.RevealKind.BLOCK) {
                        next.computeIfAbsent(reveal.id(), id -> new ArrayList<>()).add(node.id());
                    }
                }
            }
            blockRevealers = next;
            treeGeneration = generation;
            LOGGER.debug("research_lib: Jade block lock view rebuilt, {} locked block ids", next.size());
        }
        return blockRevealers;
    }

    @Override
    public ResourceLocation getUid() {
        return ResearchLibJadePlugin.UID;
    }
}
