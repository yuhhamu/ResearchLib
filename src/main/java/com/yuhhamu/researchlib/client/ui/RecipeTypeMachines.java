package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * §89: "which machine is this recipe type" for a {@code research_lib:recipe_type} lock - its icon and
 * name in the editor and in the tree's unlock list. The vanilla stations come from
 * {@link CompositeRecipeIcon#RECIPE_TYPE_MACHINE_ICONS}; a few common modded machines are added here
 * and used only when that item actually exists. Anything else falls back to the type's first
 * recipe's result as the icon and its path as the name.
 */
public final class RecipeTypeMachines {

    private static final Map<String, String> MODDED = new HashMap<>();

    static {
        // Mekanism (machine block item ids; ignored when Mekanism is absent or an id is wrong)
        MODDED.put("mekanism:crushing", "mekanism:crusher");
        MODDED.put("mekanism:enriching", "mekanism:enrichment_chamber");
        MODDED.put("mekanism:combining", "mekanism:combiner");
        MODDED.put("mekanism:compressing", "mekanism:osmium_compressor");
        MODDED.put("mekanism:purifying", "mekanism:purification_chamber");
        MODDED.put("mekanism:injecting", "mekanism:chemical_injection_chamber");
        MODDED.put("mekanism:sawing", "mekanism:precision_sawmill");
        MODDED.put("mekanism:metallurgic_infusing", "mekanism:metallurgic_infuser");
        MODDED.put("mekanism:chemical_infusing", "mekanism:chemical_infuser");
        MODDED.put("mekanism:oxidizing", "mekanism:chemical_oxidizer");
        MODDED.put("mekanism:washing", "mekanism:chemical_washer");
        MODDED.put("mekanism:dissolution", "mekanism:chemical_dissolution_chamber");
        MODDED.put("mekanism:crystallizing", "mekanism:chemical_crystallizer");
        MODDED.put("mekanism:separating", "mekanism:electrolytic_separator");
        MODDED.put("mekanism:reaction", "mekanism:pressurized_reaction_chamber");
        MODDED.put("mekanism:rotary", "mekanism:rotary_condensentrator");
        MODDED.put("mekanism:activating", "mekanism:solar_neutron_activator");
        MODDED.put("mekanism:centrifuging", "mekanism:isotopic_centrifuge");
        MODDED.put("mekanism:nucleosynthesizing", "mekanism:antiprotonic_nucleosynthesizer");
        MODDED.put("mekanism:evaporating", "mekanism:thermal_evaporation_controller");
        MODDED.put("mekanism:painting", "mekanism:painting_machine");
        MODDED.put("mekanism:pigment_extracting", "mekanism:pigment_extractor");
        MODDED.put("mekanism:pigment_mixing", "mekanism:pigment_mixer");
        // AE2
        MODDED.put("ae2:inscriber", "ae2:inscriber");
        MODDED.put("ae2:charger", "ae2:charger");
    }

    private RecipeTypeMachines() {
    }

    /** The machine's item, when one is known and registered. */
    public static Optional<Item> machineItem(ResourceLocation typeId) {
        ResourceLocation itemId = CompositeRecipeIcon.RECIPE_TYPE_MACHINE_ICONS.get(typeId);
        if (itemId == null) {
            String modded = MODDED.get(typeId.toString());
            itemId = modded == null ? null : ResourceLocation.tryParse(modded);
        }
        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
            return Optional.empty();
        }
        Item item = BuiltInRegistries.ITEM.get(itemId);
        return item == Items.AIR ? Optional.empty() : Optional.of(item);
    }

    public static ItemStack icon(ResourceLocation typeId) {
        Optional<Item> machine = machineItem(typeId);
        if (machine.isPresent()) {
            return new ItemStack(machine.get());
        }
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
                if (typeId.equals(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()))) {
                    try {
                        ItemStack result = recipe.getResultItem(level.registryAccess());
                        if (!result.isEmpty()) {
                            return result.copy();
                        }
                    } catch (RuntimeException ignored) {
                        // a recipe that cannot answer getResultItem without a container: keep looking
                    }
                }
            }
        }
        return new ItemStack(Items.BARRIER);
    }

    public static String name(ResourceLocation typeId) {
        Optional<Item> machine = machineItem(typeId);
        if (machine.isPresent()) {
            return new ItemStack(machine.get()).getHoverName().getString();
        }
        String path = typeId.getPath().replace('_', ' ');
        return path.isEmpty() ? typeId.toString() : path.substring(0, 1).toUpperCase(Locale.ROOT) + path.substring(1);
    }

    /** How many recipes of this type the client knows. */
    public static int recipeCount(ResourceLocation typeId) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return 0;
        }
        int count = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            if (typeId.equals(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()))) {
                count++;
            }
        }
        return count;
    }
}
