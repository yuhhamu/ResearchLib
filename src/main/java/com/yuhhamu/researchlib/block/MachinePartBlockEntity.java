package com.yuhhamu.researchlib.block;

import com.yuhhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nullable;

public class MachinePartBlockEntity extends BlockEntity {

    public MachinePartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_PART.get(), pos, state);
    }

    @Nullable
    public BlockEntity master() {
        if (level == null || !(getBlockState().getBlock() instanceof ResearchMachineBlock machine)) {
            return null;
        }
        BlockPos masterPos = machine.masterPos(getBlockState(), worldPosition);
        if (masterPos.equals(worldPosition)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(masterPos);
        return be instanceof MachinePartBlockEntity ? null : be;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (getBlockState().getBlock() instanceof ResearchMachineBlock machine
                && machine.machineSpec().isPort(machine.machineSpec().partOf(getBlockState()))) {
            BlockEntity master = master();
            if (master != null) {
                return master.getCapability(cap, side);
            }
        }
        return super.getCapability(cap, side);
    }
}
