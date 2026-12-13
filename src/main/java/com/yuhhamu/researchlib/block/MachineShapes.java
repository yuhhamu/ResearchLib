package com.yuhhamu.researchlib.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.List;

public final class MachineShapes {

    public static final int REMOVE_FLAGS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;

    public static double reachBonus(BlockState state) {
        return state.getBlock() instanceof ResearchMachineBlock machine ? machine.machineSpec().reachBonus() : 0.0;
    }

    public static boolean canPlace(MachineSpec spec, BlockPlaceContext context, Direction facing) {
        if (!spec.multipart()) {
            return true;
        }
        Level level = context.getLevel();
        BlockPos origin = context.getClickedPos();
        List<BlockPos> positions = spec.positions(origin, facing);
        for (int i = 1; i < positions.size(); i++) {
            BlockPos p = positions.get(i);
            if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p)
                    || !level.getBlockState(p).canBeReplaced(context)) {
                return false;
            }
        }
        return true;
    }

    public static void placeParts(Level level, BlockPos master, BlockState masterState, MachineSpec spec, Direction facing) {
        IntegerProperty part = spec.partProperty();
        if (part == null || level.isClientSide) {
            return;
        }
        List<BlockPos> positions = spec.positions(master, facing);
        for (int i = 1; i < positions.size(); i++) {
            level.setBlock(positions.get(i), masterState.setValue(part, i), Block.UPDATE_ALL);
        }
    }

    public static void removeOthers(Level level, BlockPos pos, BlockState state, MachineSpec spec, Direction facing) {
        IntegerProperty part = spec.partProperty();
        if (part == null || level.isClientSide) {
            return;
        }
        int self = spec.partOf(state);
        BlockPos master = spec.masterPos(pos, facing, self);
        List<BlockPos> positions = spec.positions(master, facing);
        for (int i = 0; i < positions.size(); i++) {
            if (i == self) {
                continue;
            }
            BlockPos p = positions.get(i);
            BlockState other = level.getBlockState(p);
            if (other.is(state.getBlock()) && other.getValue(part) == i
                    && ((ResearchMachineBlock) state.getBlock()).facingOf(other) == facing) {
                if (i == 0) {
                    level.destroyBlock(p, true);
                } else {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), REMOVE_FLAGS);
                }
            }
        }
    }

    public static void beforePlayerBreak(Level level, BlockPos pos, BlockState state, Player player, MachineSpec spec, Direction facing) {
        if (level.isClientSide || !spec.multipart()) {
            return;
        }
        int self = spec.partOf(state);
        if (self == 0) {
            return;
        }
        BlockPos master = spec.masterPos(pos, facing, self);
        BlockState masterState = level.getBlockState(master);
        if (!masterState.is(state.getBlock())) {
            return;
        }
        if (player.isCreative()) {
            level.setBlock(master, Blocks.AIR.defaultBlockState(), REMOVE_FLAGS);
        } else {
            level.destroyBlock(master, true, player);
        }
    }

    public static void setActive(Level level, BlockPos master, BlockState masterState, MachineSpec spec,
                                 Direction facing, BooleanProperty active, boolean value) {
        IntegerProperty part = spec.partProperty();
        if (part == null) {
            return;
        }
        List<BlockPos> positions = spec.positions(master, facing);
        for (int i = 1; i < positions.size(); i++) {
            BlockPos p = positions.get(i);
            BlockState other = level.getBlockState(p);
            if (other.is(masterState.getBlock()) && other.getValue(part) == i && other.getValue(active) != value) {
                level.setBlock(p, other.setValue(active, value), Block.UPDATE_CLIENTS);
            }
        }
    }

    private MachineShapes() {
    }
}
