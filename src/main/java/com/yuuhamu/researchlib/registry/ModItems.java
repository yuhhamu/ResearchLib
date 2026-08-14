package com.yuuhamu.researchlib.registry;

import com.yuuhamu.researchlib.ResearchLibMod;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ResearchLibMod.MODID);

    public static final RegistryObject<Item> RESEARCH_LAB = ITEMS.register("research_lab",
            () -> new BlockItem(ModBlocks.RESEARCH_LAB.get(), new Item.Properties()));

    private ModItems() {
    }
}
