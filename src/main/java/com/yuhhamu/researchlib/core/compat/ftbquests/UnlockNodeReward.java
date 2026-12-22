package com.yuhhamu.researchlib.core.compat.ftbquests;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Quest reward that unlocks a research node for the claiming player's ResearchLib scope, with the
 * same effects as {@code /research grant}: prerequisites and science pack costs are not required.
 */
public class UnlockNodeReward extends Reward {

    private static final Logger LOGGER = LogUtils.getLogger();

    private String node = "";

    public UnlockNodeReward(long id, Quest quest) {
        super(id, quest);
    }

    @Override
    public RewardType getType() {
        return FtbQuestsCompat.unlockNodeReward;
    }

    @Override
    public void writeData(CompoundTag tag) {
        super.writeData(tag);
        tag.putString("node", node);
    }

    @Override
    public void readData(CompoundTag tag) {
        super.readData(tag);
        node = tag.getString("node");
    }

    @Override
    public void writeNetData(FriendlyByteBuf buffer) {
        super.writeNetData(buffer);
        buffer.writeUtf(node);
    }

    @Override
    public void readNetData(FriendlyByteBuf buffer) {
        super.readNetData(buffer);
        node = buffer.readUtf();
    }

    @Override
    public void fillConfigGroup(ConfigGroup config) {
        super.fillConfigGroup(config);
        config.addString("node", node, value -> node = value.trim(), "", NodeDisplay.NODE_PATTERN)
                .setNameKey("research_lib.ftbquests.node");
    }

    @Override
    public void claim(ServerPlayer player, boolean notify) {
        ResourceLocation nodeId = NodeDisplay.parse(node);
        if (nodeId == null) {
            LOGGER.warn("research_lib: quest reward {} has no valid research node: '{}'", getCodeString(), node);
            return;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        if (ResearchProgressStore.adminGrant(player.server.overworld(), scopeKey, nodeId)) {
            LOGGER.debug("research_lib: quest reward {} unlocked {} for scope {}", getCodeString(), nodeId, scopeKey);
        } else if (ResearchProgressStore.isUnlocked(player.server.overworld(), scopeKey, nodeId)) {
            LOGGER.debug("research_lib: quest reward {}: {} already unlocked for scope {}", getCodeString(), nodeId, scopeKey);
        } else {
            LOGGER.warn("research_lib: quest reward {} could not unlock {} (unknown node, cycle, or disabled tree)",
                    getCodeString(), nodeId);
        }
    }

    @Override
    public Component getAltTitle() {
        return Component.translatable("research_lib.ftbquests.reward_title", NodeDisplay.name(node));
    }

    @Override
    public Icon getAltIcon() {
        return NodeDisplay.icon(node, super.getAltIcon());
    }
}
