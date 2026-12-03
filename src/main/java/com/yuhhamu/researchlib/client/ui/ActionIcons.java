package com.yuhhamu.researchlib.client.ui;

import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * §93 (2026-12-03, Beta前の実機確認「詳細パネルの行動ロックが『?』のまま」): a representative item for
 * each built-in action lock, so an action unlock reads as a picture like every other unlock instead
 * of the neutral placeholder chip. Client-only and purely cosmetic - the action's name stays the
 * hover text, and an action id without an entry (a modpack's own Tier2 action, §14.8) keeps the
 * placeholder.
 */
public final class ActionIcons {

    private static final Map<String, String> ICONS = new HashMap<>();

    static {
        // Tier1 (§14.4)
        ICONS.put("nether_portal_creation", "obsidian");
        ICONS.put("animal_breeding", "wheat");
        ICONS.put("crop_planting", "wheat_seeds");
        ICONS.put("crop_harvest", "hay_block");
        ICONS.put("bonemeal_use", "bone_meal");
        // vanilla_progress (§90)
        ICONS.put("ancient_city_navigation", "sculk_shrieker");
        ICONS.put("end_city_raid", "purpur_block");
        ICONS.put("nether_fortress_raid", "nether_bricks");
        ICONS.put("woodland_mansion_raid", "dark_oak_planks");
        ICONS.put("shipwreck_exploration", "oak_boat");
        ICONS.put("treasure_map_hunting", "map");
        ICONS.put("ocean_monument_raid", "prismarine");
        ICONS.put("deep_dark_exploration", "sculk");
        ICONS.put("blaze_hunting", "blaze_rod");
        ICONS.put("wither_skull_collection", "wither_skeleton_skull");
        ICONS.put("echo_shard_collection", "echo_shard");
        ICONS.put("villager_trading", "emerald");
        ICONS.put("wolf_taming", "bone");
        ICONS.put("horse_taming", "saddle");
        ICONS.put("sheep_shearing", "shears");
        ICONS.put("dolphin_favorite_item", "cod");
        ICONS.put("llama_caravan_use", "lead");
        ICONS.put("piglin_bartering", "gold_ingot");
        ICONS.put("pumpkin_carving", "carved_pumpkin");
        ICONS.put("nether_wart_farming", "nether_wart");
        ICONS.put("chorus_fruit_farming", "chorus_fruit");
        ICONS.put("coral_block_transport", "tube_coral_block");
        ICONS.put("weapon_enchanting", "iron_sword");
        ICONS.put("tool_enchanting", "iron_pickaxe");
        ICONS.put("armor_enchanting", "iron_chestplate");
        ICONS.put("anvil_advanced_repair", "anvil");
        ICONS.put("curse_removal", "grindstone");
        ICONS.put("banner_pattern_collection", "flower_banner_pattern");
        ICONS.put("heraldic_shield_display", "loom");
        ICONS.put("shield_blocking", "shield");
        ICONS.put("elytra_flight", "elytra");
        ICONS.put("totem_of_undying_use", "totem_of_undying");
        ICONS.put("warden_evasion", "sculk_sensor");
        ICONS.put("end_portal_stronghold_search", "ender_eye");
        ICONS.put("ender_dragon_battle_prep", "end_crystal");
        ICONS.put("ender_dragon_slaying", "dragon_head");
    }

    private ActionIcons() {
    }

    /** The item to draw for {@code actionId}, or empty for an action this mod does not define. */
    public static Optional<ResourceLocation> iconFor(ResourceLocation actionId) {
        if (!ResearchLib.MODID.equals(actionId.getNamespace())) {
            return Optional.empty();
        }
        String path = ICONS.get(actionId.getPath());
        if (path == null) {
            return Optional.empty();
        }
        ResourceLocation itemId = new ResourceLocation("minecraft", path);
        return BuiltInRegistries.ITEM.get(itemId) == Items.AIR ? Optional.empty() : Optional.of(itemId);
    }
}
