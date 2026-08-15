package com.yuuhamu.researchlib;

import com.yuuhamu.researchlib.client.ClientSetup;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.compat.vanilla.VanillaStationBlocks;
import com.yuuhamu.researchlib.core.lock.ModLockTargets;
import com.yuuhamu.researchlib.core.module.ModModuleEffects;
import com.yuuhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.trigger.ModTriggerConditions;
import com.yuuhamu.researchlib.core.unlock.ModUnlockEffects;
import com.yuuhamu.researchlib.network.NetworkHandler;
import com.yuuhamu.researchlib.registry.ModBlockEntities;
import com.yuuhamu.researchlib.registry.ModBlocks;
import com.yuuhamu.researchlib.registry.ModCreativeTabs;
import com.yuuhamu.researchlib.registry.ModItems;
import com.yuuhamu.researchlib.registry.ModMenuTypes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(ResearchLib.MODID)
public class ResearchLib {

    public static final String MODID = "research_lib";

    public ResearchLib() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenuTypes.MENU_TYPES.register(modEventBus);

        ModModuleEffects.bootstrap();
        ModTriggerConditions.bootstrap(); // §6.10: force-registers craft_item/pickup_item before any data reload
        ModLockTargets.bootstrap(); // §14.2: force-registers research_lib:recipe before any data reload
        ModUnlockEffects.bootstrap(); // §14.6: force-registers research_lib:fire_event before any data reload
        // §12.7: registers the vanilla furnace-family/campfire predicate into TrackedMachineBlocks.
        // Future per-mod compat modules (Mekanism, etc.) add their own bootstrap() call here too.
        VanillaStationBlocks.bootstrap();
        ResearchScopeResolver.install(new DefaultScopeResolver());

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onConfigLoad);

        // Guarded to CLIENT only: RegisterKeyMappingsEvent's signature carries a (client-only)
        // net.minecraft.client.Options, so merely registering a listener for it - even one that
        // never runs - makes Forge's EventBus reflectively load that class while resolving the
        // listener's generic event type, which crashes a DEDICATED_SERVER via RuntimeDistCleaner.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modEventBus.addListener(ClientSetup::init);
            modEventBus.addListener(ClientSetup::onRegisterKeyMappings);
        }

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ResearchLibServerConfig.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkHandler::register);
    }

    private void onConfigLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ResearchLibServerConfig.SPEC) {
            ResearchLibServerConfig.applyToModuleCoefficients();
        }
    }
}
