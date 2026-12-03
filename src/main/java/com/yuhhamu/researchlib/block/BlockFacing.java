package com.yuhhamu.researchlib.block;

import net.minecraft.core.Direction;

/**
 * Facing maths shared by the bench/lab blocks and their renderers (no client classes here, so it
 * is safe to reference from common code such as {@code animateTick}). Both block models are
 * authored with their "front" (the side the player stands at) on +Z, i.e. facing SOUTH, and the
 * blockstate files rotate them with the vanilla {@code y} property, which is clockwise when viewed
 * from above (NORTH → EAST for {@code y=90}).
 */
public final class BlockFacing {

    private BlockFacing() {
    }

    /** The blockstate {@code y} rotation used for the given horizontal facing. */
    public static int blockstateYRotation(Direction facing) {
        return switch (facing) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
    }

    /** Rotates a model-local point (0..1 block units, authored facing SOUTH) into block-local space for {@code facing}. */
    public static double[] rotatePoint(Direction facing, double x, double y, double z) {
        double rad = Math.toRadians(blockstateYRotation(facing));
        double dx = x - 0.5;
        double dz = z - 0.5;
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        return new double[]{dx * c - dz * s + 0.5, y, dx * s + dz * c + 0.5};
    }
}
