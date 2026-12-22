package com.yuhhamu.researchlib.core.compat.ftbquests;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.RewardType;
import dev.ftb.mods.ftbquests.quest.reward.RewardTypes;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * FTB Quests integration: a "research node unlocked" task and an "unlock research node" reward.
 * Only load this class when {@code ftbquests} is present.
 */
public final class FtbQuestsCompat {

    private static final Logger LOGGER = LogUtils.getLogger();

    static TaskType researchNodeTask;
    static RewardType unlockNodeReward;

    public static void register() {
        researchNodeTask = TaskTypes.register(new ResourceLocation(ResearchLib.MODID, "research_node"),
                ResearchNodeTask::new, () -> Icons.BOOK);
        unlockNodeReward = RewardTypes.register(new ResourceLocation(ResearchLib.MODID, "unlock_node"),
                UnlockNodeReward::new, () -> Icons.BOOK);
        MinecraftForge.EVENT_BUS.addListener(FtbQuestsCompat::onNodeUnlocked);
        LOGGER.info("research_lib: registered FTB Quests task and reward types");
    }

    private static void onNodeUnlocked(ResearchNodeUnlockedEvent event) {
        MinecraftServer server = event.level().getServer();
        UUID scopeKey = event.scopeKey();
        ResourceLocation nodeId = event.nodeId();
        server.tell(new TickTask(server.getTickCount(), () -> submitTasks(server, scopeKey, nodeId)));
    }

    private static void submitTasks(MinecraftServer server, UUID scopeKey, ResourceLocation nodeId) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) {
            LOGGER.debug("research_lib: no FTB quest file, skipping task check for {}", nodeId);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                continue;
            }
            TeamData data = file.getOrCreateTeamData(player);
            if (data == null || data.isLocked()) {
                LOGGER.debug("research_lib: FTB Quests data missing or locked for {}", player.getScoreboardName());
                continue;
            }
            file.withPlayerContext(player, () -> {
                for (Task task : file.getAllTasks()) {
                    if (task instanceof ResearchNodeTask research && research.matches(nodeId)
                            && data.canStartTasks(task.getQuest())) {
                        LOGGER.debug("research_lib: submitting quest task {} for {} after unlock of {}",
                                task.getCodeString(), player.getScoreboardName(), nodeId);
                        task.submitTask(data, player);
                    }
                }
            });
        }
    }

    private FtbQuestsCompat() {
    }
}
