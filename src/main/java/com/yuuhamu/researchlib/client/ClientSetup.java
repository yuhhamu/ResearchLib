package com.yuuhamu.researchlib.client;

import com.yuuhamu.researchlib.registry.ModMenuTypes;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-side setup entry point (design doc §6.4/§6.7 GUIs). */
public final class ClientSetup {

    private ClientSetup() {
    }

    public static void init(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ModMenuTypes.RESEARCH_LAB.get(), ResearchLabScreen::new));
        event.enqueueWork(() -> MenuScreens.register(ModMenuTypes.RESEARCH_BENCH.get(), ResearchBenchScreen::new));
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ModKeyMappings.OPEN_RESEARCH_TREE);
    }
}
