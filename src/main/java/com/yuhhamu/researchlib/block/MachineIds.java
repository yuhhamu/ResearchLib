package com.yuhhamu.researchlib.block;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

public final class MachineIds {

    public static ResourceLocation labTier(ResourceLocation id) {
        Block block = ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
        return block instanceof ResearchLabBlock lab ? lab.labTierId() : id;
    }

    public static ResourceLocation bench(ResourceLocation id) {
        Block block = ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
        return block instanceof ResearchBenchBlock bench ? bench.benchId() : id;
    }

    private MachineIds() {
    }
}
