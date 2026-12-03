package com.yuhhamu.researchlib.registry;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.item.ResearchModuleItem;
import com.yuhhamu.researchlib.item.SciencePackItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Item registration, including the T1-T3 speed/productivity/efficiency modules (design doc section 7.3). */
public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ResearchLib.MODID);

    public static final RegistryObject<Item> RESEARCH_LAB = ITEMS.register("research_lab",
            () -> new BlockItem(ModBlocks.RESEARCH_LAB.get(), new Item.Properties()));

    public static final RegistryObject<Item> RESEARCH_BENCH = ITEMS.register("research_bench",
            () -> new BlockItem(ModBlocks.RESEARCH_BENCH.get(), new Item.Properties()));

    public static final RegistryObject<ResearchModuleItem> SPEED_MODULE_1 = registerModule("speed", 1);
    public static final RegistryObject<ResearchModuleItem> SPEED_MODULE_2 = registerModule("speed", 2);
    public static final RegistryObject<ResearchModuleItem> SPEED_MODULE_3 = registerModule("speed", 3);

    public static final RegistryObject<ResearchModuleItem> PRODUCTIVITY_MODULE_1 = registerModule("productivity", 1);
    public static final RegistryObject<ResearchModuleItem> PRODUCTIVITY_MODULE_2 = registerModule("productivity", 2);
    public static final RegistryObject<ResearchModuleItem> PRODUCTIVITY_MODULE_3 = registerModule("productivity", 3);

    public static final RegistryObject<ResearchModuleItem> EFFICIENCY_MODULE_1 = registerModule("efficiency", 1);
    public static final RegistryObject<ResearchModuleItem> EFFICIENCY_MODULE_2 = registerModule("efficiency", 2);
    public static final RegistryObject<ResearchModuleItem> EFFICIENCY_MODULE_3 = registerModule("efficiency", 3);

    public static final RegistryObject<Item> PRIMITIVE_SCIENCE_PACK = ITEMS.register("primitive_science_pack",
            () -> new SciencePackItem(new Item.Properties()));
    public static final RegistryObject<Item> PROCESSED_SCIENCE_PACK = ITEMS.register("processed_science_pack",
            () -> new SciencePackItem(new Item.Properties()));
    public static final RegistryObject<Item> METAL_SCIENCE_PACK = ITEMS.register("metal_science_pack",
            () -> new SciencePackItem(new Item.Properties()));
    public static final RegistryObject<Item> DIMENSIONAL_SCIENCE_PACK = ITEMS.register("dimensional_science_pack",
            () -> new SciencePackItem(new Item.Properties()));
    public static final RegistryObject<Item> NETHERITE_SCIENCE_PACK = ITEMS.register("netherite_science_pack",
            () -> new SciencePackItem(new Item.Properties()));

    private static RegistryObject<ResearchModuleItem> registerModule(String type, int tier) {
        ResourceLocation typeId = new ResourceLocation(ResearchLib.MODID, type);
        return ITEMS.register(type + "_module_" + tier,
                () -> new ResearchModuleItem(typeId, tier, new Item.Properties()));
    }

    private ModItems() {
    }
}
