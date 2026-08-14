package com.yuuhamu.researchlib.core.data;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;

import java.util.Map;

/**
 * Central access point for all data-driven definitions loaded from datapacks (design doc §6.2 /
 * §7.3 / §7.5). Each nested reload listener repopulates its map whenever the server (re)loads
 * data (world load / {@code /reload}).
 */
public final class ResearchDataManager {

    public static final ResearchCurrencyReloadListener CURRENCIES = new ResearchCurrencyReloadListener();
    public static final ResearchConversionReloadListener CONVERSIONS = new ResearchConversionReloadListener();
    public static final ResearchNodeReloadListener NODES = new ResearchNodeReloadListener();
    public static final ResearchModuleReloadListener MODULES = new ResearchModuleReloadListener();
    public static final ResearchLabTierReloadListener LAB_TIERS = new ResearchLabTierReloadListener();

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(CURRENCIES);
        event.addListener(CONVERSIONS);
        event.addListener(NODES);
        event.addListener(MODULES);
        event.addListener(LAB_TIERS);
    }

    public static Map<ResourceLocation, ResearchCurrency> currencies() {
        return CURRENCIES.entries();
    }

    public static Map<ResourceLocation, ResearchConversion> conversions() {
        return CONVERSIONS.entries();
    }

    public static Map<ResourceLocation, ResearchNode> nodes() {
        return NODES.entries();
    }

    public static Map<ResourceLocation, ResearchModule> modules() {
        return MODULES.entries();
    }

    public static Map<ResourceLocation, ResearchLabTier> labTiers() {
        return LAB_TIERS.entries();
    }

    private ResearchDataManager() {
    }
}
