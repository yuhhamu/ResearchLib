package com.yuhhamu.researchlib.registry;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.block.ResearchBenchBlockEntity;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
import com.yuhhamu.researchlib.block.ResearchLabBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ResearchLib.MODID);

    public static final RegistryObject<BlockEntityType<ResearchLabBlockEntity>> RESEARCH_LAB = BLOCK_ENTITIES.register(
            "research_lab",
            () -> BlockEntityType.Builder.of(
                    (pos, state) -> new ResearchLabBlockEntity(pos, state, ((ResearchLabBlock) state.getBlock()).labTierId()),
                    ModBlocks.RESEARCH_LAB.get()
            ).build(null)
    );

    public static final RegistryObject<BlockEntityType<ResearchBenchBlockEntity>> RESEARCH_BENCH = BLOCK_ENTITIES.register(
            "research_bench",
            () -> BlockEntityType.Builder.of(
                    (pos, state) -> new ResearchBenchBlockEntity(pos, state, ((ResearchBenchBlock) state.getBlock()).benchId()),
                    ModBlocks.RESEARCH_BENCH.get()
            ).build(null)
    );

    private ModBlockEntities() {
    }
}
