package com.yuhhamu.researchlib.core.compat.jade;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.slf4j.Logger;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade integration, discovered by Jade through {@link WailaPlugin}; never loaded without Jade. */
@WailaPlugin
public final class ResearchLibJadePlugin implements IWailaPlugin {

    static final ResourceLocation UID = new ResourceLocation(ResearchLib.MODID, "lock_info");

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(MachineLockDataProvider.INSTANCE, AbstractFurnaceBlockEntity.class);
        registration.registerBlockDataProvider(MachineLockDataProvider.INSTANCE, CampfireBlockEntity.class);
        registration.registerBlockDataProvider(MachineLockDataProvider.INSTANCE, BrewingStandBlockEntity.class);
        LOGGER.debug("research_lib: registered Jade server data providers");
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(LockTooltipProvider.INSTANCE, Block.class);
        LOGGER.debug("research_lib: registered Jade tooltip provider");
    }
}
