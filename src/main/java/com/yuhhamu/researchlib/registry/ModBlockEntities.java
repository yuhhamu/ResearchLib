package com.yuhhamu.researchlib.registry;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.block.ResearchBenchBlockEntity;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
import com.yuhhamu.researchlib.block.ResearchLabBlockEntity;
import com.yuhhamu.researchlib.block.MachinePartBlockEntity;
import com.yuhhamu.researchlib.block.ResearchMachineBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.HashSet;
import java.util.Set;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ResearchLib.MODID);

    public static final RegistryObject<BlockEntityType<ResearchLabBlockEntity>> RESEARCH_LAB = BLOCK_ENTITIES.register(
            "research_lab",
            () -> BlockEntityType.Builder.<ResearchLabBlockEntity>of(
                    (pos, state) -> new ResearchLabBlockEntity(pos, state, ((ResearchLabBlock) state.getBlock()).labTierId()),
                    blocksOf(ResearchLabBlock.class)).build(null)
    );

    public static final RegistryObject<BlockEntityType<ResearchBenchBlockEntity>> RESEARCH_BENCH = BLOCK_ENTITIES.register(
            "research_bench",
            () -> BlockEntityType.Builder.<ResearchBenchBlockEntity>of(
                    (pos, state) -> new ResearchBenchBlockEntity(pos, state, ((ResearchBenchBlock) state.getBlock()).benchId()),
                    blocksOf(ResearchBenchBlock.class)).build(null)
    );

    public static final RegistryObject<BlockEntityType<MachinePartBlockEntity>> MACHINE_PART = BLOCK_ENTITIES.register(
            "machine_part",
            () -> BlockEntityType.Builder.of(MachinePartBlockEntity::new, multipartBlocks()).build(null)
    );

    private static Block[] blocksOf(Class<? extends Block> type) {
        Set<Block> blocks = new HashSet<>();
        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            if (type.isInstance(block)) {
                blocks.add(block);
            }
        }
        return blocks.toArray(Block[]::new);
    }

    private static Block[] multipartBlocks() {
        Set<Block> blocks = new HashSet<>();
        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            if (block instanceof ResearchMachineBlock machine && machine.machineSpec().multipart()) {
                blocks.add(block);
            }
        }
        return blocks.toArray(Block[]::new);
    }

    private ModBlockEntities() {
    }
}
