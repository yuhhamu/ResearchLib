package com.yuuhamu.researchlib;

import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuuhamu.researchlib.network.NetworkHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side data lifecycle wiring (design doc §6.2/§6.9): reload listener registration + client sync. */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class ModEventHandler {

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        ResearchDataManager.onAddReloadListeners(event);
    }

    /** Fires on player join and after {@code /reload}; covers §6.9 sync timings (1) and (2). */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ResearchRecipeIndex.rebuild();
        ServerPlayer player = event.getPlayer();
        if (player != null) {
            NetworkHandler.syncToPlayer(player);
        } else {
            event.getPlayerList().getPlayers().forEach(NetworkHandler::syncToPlayer);
        }
    }

    private ModEventHandler() {
    }
}
