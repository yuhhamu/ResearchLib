package com.yuhhamu.researchlib.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public interface ResearchMachineBlock {

    MachineSpec machineSpec();

    default Direction facingOf(BlockState state) {
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.SOUTH;
    }

    default BlockPos masterPos(BlockState state, BlockPos pos) {
        MachineSpec spec = machineSpec();
        return spec.masterPos(pos, facingOf(state), spec.partOf(state));
    }
}
