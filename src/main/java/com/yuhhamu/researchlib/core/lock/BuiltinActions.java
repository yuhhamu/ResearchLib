package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * §97: every action id ResearchLib itself handles (Tier1 §14.4 + vanilla_progress §90), for
 * script typings. Mods and modpacks can gate more ids (§14.8) - those are not listed here.
 */
public final class BuiltinActions {

    private static final List<String> PATHS = List.of(
            "nether_portal_creation", "animal_breeding", "crop_planting", "crop_harvest", "bonemeal_use",
            "ancient_city_navigation", "end_city_raid", "nether_fortress_raid", "woodland_mansion_raid",
            "shipwreck_exploration", "treasure_map_hunting", "ocean_monument_raid", "deep_dark_exploration",
            "blaze_hunting", "wither_skull_collection", "echo_shard_collection",
            "villager_trading", "wolf_taming", "horse_taming", "sheep_shearing", "dolphin_favorite_item",
            "llama_caravan_use", "piglin_bartering", "pumpkin_carving",
            "nether_wart_farming", "chorus_fruit_farming", "coral_block_transport",
            "weapon_enchanting", "tool_enchanting", "armor_enchanting", "anvil_advanced_repair", "curse_removal",
            "banner_pattern_collection", "heraldic_shield_display",
            "shield_blocking", "elytra_flight", "totem_of_undying_use", "warden_evasion",
            "end_portal_stronghold_search", "ender_dragon_battle_prep", "ender_dragon_slaying");

    public static List<ResourceLocation> ids() {
        return PATHS.stream().map(p -> new ResourceLocation(ResearchLib.MODID, p)).toList();
    }

    private BuiltinActions() {
    }
}
