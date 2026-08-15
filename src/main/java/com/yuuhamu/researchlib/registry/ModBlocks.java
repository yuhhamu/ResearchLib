package com.yuuhamu.researchlib.registry;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.block.ResearchBenchBlock;
import com.yuuhamu.researchlib.block.ResearchLabBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, ResearchLib.MODID);

    public static final RegistryObject<Block> RESEARCH_LAB = BLOCKS.register("research_lab",
            () -> new ResearchLabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(3.5f)
                    .requiresCorrectToolForDrops(),
                    new ResourceLocation(ResearchLib.MODID, "lab")));

    // §6.12: the primitive, power-free "manual" research station usable before an electric lab.
    public static final RegistryObject<Block> RESEARCH_BENCH = BLOCKS.register("research_bench",
            () -> new ResearchBenchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f),
                    new ResourceLocation(ResearchLib.MODID, "bench")));

    private ModBlocks() {
    }
}
