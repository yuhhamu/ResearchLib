package com.yuhhamu.researchlib.registry;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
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
                    .noOcclusion() // custom model (2026-09-10): not a full cube, neighbours must keep their faces
                    .requiresCorrectToolForDrops(),
                    new ResourceLocation(ResearchLib.MODID, "lab")));

    // §6.12: the primitive, power-free "manual" research station usable before an electric lab.
    public static final RegistryObject<Block> RESEARCH_BENCH = BLOCKS.register("research_bench",
            () -> new ResearchBenchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .noOcclusion(), // custom model (2026-09-10): not a full cube, neighbours must keep their faces
                    new ResourceLocation(ResearchLib.MODID, "bench")));

    private ModBlocks() {
    }
}
