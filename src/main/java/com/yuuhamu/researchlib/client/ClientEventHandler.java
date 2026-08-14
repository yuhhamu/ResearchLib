package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.ResearchLib;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Handles the {@link ModKeyMappings#OPEN_RESEARCH_TREE} keybind (design doc §6.4). */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEventHandler {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        while (ModKeyMappings.OPEN_RESEARCH_TREE.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new ResearchTreeScreen());
            }
        }
    }

    private ClientEventHandler() {
    }
}
