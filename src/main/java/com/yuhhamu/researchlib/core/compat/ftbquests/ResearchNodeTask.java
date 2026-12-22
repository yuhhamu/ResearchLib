package com.yuhhamu.researchlib.core.compat.ftbquests;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.AbstractBooleanTask;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Quest task that completes once the player's ResearchLib scope has unlocked a research node.
 * Completion is permanent, like FTB Quests' own stage task: revoking the node later does not
 * reopen the task.
 */
public class ResearchNodeTask extends AbstractBooleanTask {

    private String node = "";

    public ResearchNodeTask(long id, Quest quest) {
        super(id, quest);
    }

    @Override
    public TaskType getType() {
        return FtbQuestsCompat.researchNodeTask;
    }

    boolean matches(ResourceLocation nodeId) {
        return nodeId.equals(NodeDisplay.parse(node));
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
    public Component getAltTitle() {
        return Component.translatable("research_lib.ftbquests.task_title", NodeDisplay.name(node));
    }

    @Override
    public Icon getAltIcon() {
        return NodeDisplay.icon(node, super.getAltIcon());
    }

    @Override
    public int autoSubmitOnPlayerTick() {
        return 20;
    }

    @Override
    public boolean canSubmit(TeamData teamData, ServerPlayer player) {
        ResourceLocation nodeId = NodeDisplay.parse(node);
        return nodeId != null && ResearchProgressStore.isUnlocked(player.server.overworld(),
                ResearchScopeResolver.get().resolveScopeKey(player), nodeId);
    }
}
