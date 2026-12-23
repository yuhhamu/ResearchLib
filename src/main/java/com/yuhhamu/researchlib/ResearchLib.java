package com.yuhhamu.researchlib;

import com.yuhhamu.researchlib.core.compat.arsnouveau.ArsGlyphLock;
import com.yuhhamu.researchlib.core.compat.irons.IronsSpellLock;
import com.yuhhamu.researchlib.core.compat.industrialforegoing.InfinityTierCap;
import com.yuhhamu.researchlib.core.compat.accessories.AccessoriesEquipLock;
import com.yuhhamu.researchlib.core.compat.apotheosis.ApothSocketLock;
import com.yuhhamu.researchlib.client.ClientSetup;
import com.yuhhamu.researchlib.core.compat.generic.GenericMachineTrackingPack;
import com.yuhhamu.researchlib.core.compat.curios.CuriosEquipLock;
import com.yuhhamu.researchlib.core.compat.immersiveengineering.IEMultiblockFormLock;
import com.yuhhamu.researchlib.core.compat.enderio.EnderIORecipes;
import com.yuhhamu.researchlib.core.compat.ftbquests.FtbQuestsCompat;
import com.yuhhamu.researchlib.core.compat.mekanism.MekanismOwners;
import com.yuhhamu.researchlib.core.compat.pneumaticcraft.PncRecipes;
import com.yuhhamu.researchlib.config.ResearchLibClientConfig;
import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ModLockTargets;
import com.yuhhamu.researchlib.core.module.ModModuleEffects;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.DefaultRecipesEnabledCondition;
import com.yuhhamu.researchlib.core.trigger.ModTriggerConditions;
import com.yuhhamu.researchlib.core.unlock.ModUnlockEffects;
import com.yuhhamu.researchlib.core.compat.opac.OpacClaimActions;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import com.yuhhamu.researchlib.registry.ModBlocks;
import com.yuhhamu.researchlib.registry.ModCreativeTabs;
import com.yuhhamu.researchlib.registry.ModItems;
import com.yuhhamu.researchlib.registry.ModMenuTypes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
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
        // §66 (2026-09-08): VanillaStationBlocks.bootstrap() removed. Placer tracking is now
        // WhoPutItThere's job entirely, and it selects blocks by the #whoputitthere:tracked block
        // tag - a future per-mod compat module opts its blocks in by shipping a datapack entry for
        // that tag, not by registering a predicate here.
        ResearchScopeResolver.install(new DefaultScopeResolver());

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(GenericMachineTrackingPack::onAddPackFinders);

        // Guarded to CLIENT only: RegisterKeyMappingsEvent's signature carries a (client-only)
        // net.minecraft.client.Options, so merely registering a listener for it - even one that
        // never runs - makes Forge's EventBus reflectively load that class while resolving the
        // listener's generic event type, which crashes a DEDICATED_SERVER via RuntimeDistCleaner.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modEventBus.addListener(ClientSetup::init);
            modEventBus.addListener(ClientSetup::onRegisterKeyMappings);
            modEventBus.addListener(ClientSetup::onRegisterGuiOverlays); // §69 (F-3)
            modEventBus.addListener(ClientSetup::onRegisterRenderers); // block model animation (2026-09-10)
            modEventBus.addListener(ClientSetup::onRegisterAdditionalModels);
            modEventBus.addListener(ClientSetup::onBakingCompleted);
            modEventBus.addListener(ClientSetup::onRegisterItemDecorations); // §84
            // §69 (F-3): HUD placement/visibility is a per-player display preference, so it is a
            // CLIENT-type spec registered only on the client - a dedicated server neither has nor
            // needs the file. Registered inside the same Dist guard as the listeners above for the
            // same reason those are guarded (nothing client-only may be touched server-side).
            ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ResearchLibClientConfig.SPEC);
        }

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ResearchLibServerConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ResearchLibCommonConfig.SPEC);
        CraftingHelper.register(DefaultRecipesEnabledCondition.Serializer.INSTANCE);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkHandler::register);
        if (ModList.get().isLoaded("mekanism")) {
            MekanismOwners.register();
        }
        if (ModList.get().isLoaded("apotheosis")) {
            ApothSocketLock.register();
        }
        if (ModList.get().isLoaded("curios")) {
            CuriosEquipLock.register();
        }
        if (ModList.get().isLoaded("openpartiesandclaims")) {
            OpacClaimActions.register();
        }
        if (ModList.get().isLoaded("immersiveengineering")) {
            IEMultiblockFormLock.register();
        }
        if (ModList.get().isLoaded("industrialforegoing")) {
            InfinityTierCap.register();
        }
        if (ModList.get().isLoaded("enderio")) {
            EnderIORecipes.register();
        }
        if (ModList.get().isLoaded("pneumaticcraft")) {
            PncRecipes.register();
        }
        if (ModList.get().isLoaded("accessories")) {
            AccessoriesEquipLock.register();
        }
        if (ModList.get().isLoaded("ftbquests")) {
            event.enqueueWork(FtbQuestsCompat::register);
        }
        if (ModList.get().isLoaded("irons_spellbooks")) {
            IronsSpellLock.register();
        }
        if (ModList.get().isLoaded("ars_nouveau")) {
            ArsGlyphLock.register();
        }
    }

    private void onConfigLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ResearchLibServerConfig.SPEC) {
            ResearchLibServerConfig.applyToModuleCoefficients();
        }
    }
}
