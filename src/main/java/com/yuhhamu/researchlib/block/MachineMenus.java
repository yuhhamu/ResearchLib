package com.yuhhamu.researchlib.block;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MachineMenus {

    public static boolean stillValid(BlockEntity be, Player player) {
        Level level = be.getLevel();
        if (be.isRemoved() || level == null) {
            return false;
        }
        if (level.getBlockEntity(be.getBlockPos()) != be) {
            return false;
        }
        return player.distanceToSqr(be.getBlockPos().getX() + 0.5D, be.getBlockPos().getY() + 0.5D,
                be.getBlockPos().getZ() + 0.5D) <= 64.0D + MachineShapes.reachBonus(be.getBlockState());
    }

    private MachineMenus() {
    }
}
