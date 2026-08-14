package com.yuuhamu.researchlib.registry;

import com.yuuhamu.researchlib.ResearchLibMod;
import com.yuuhamu.researchlib.block.ResearchLabBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, ResearchLibMod.MODID);

    public static final RegistryObject<Block> RESEARCH_LAB = BLOCKS.register("research_lab",
            () -> new ResearchLabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(3.5f)
                    .requiresCorrectToolForDrops()));

    private ModBlocks() {
    }
}
