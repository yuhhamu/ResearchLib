package com.yuuhamu.researchlib;

import com.yuuhamu.researchlib.client.ClientSetup;
import com.yuuhamu.researchlib.registry.ModBlocks;
import com.yuuhamu.researchlib.registry.ModCreativeTabs;
import com.yuuhamu.researchlib.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ResearchLibMod.MODID)
public class ResearchLibMod {

    public static final String MODID = "research_lib";

    public ResearchLibMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);

        modEventBus.addListener((final FMLClientSetupEvent event) -> event.enqueueWork(ClientSetup::init));
    }
}
