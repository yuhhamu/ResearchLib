package com.yuhhamu.researchlib.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.yuhhamu.researchlib.block.BlockFacing;
import net.minecraft.core.Direction;

/**
 * Client half of {@link BlockFacing}: a vanilla blockstate {@code y} rotation is clockwise when
 * viewed from above, whereas {@link Axis#YP} is counter-clockwise, so the renderer applies the
 * negated angle. Keep the two sides of that convention in these two classes only.
 */
public final class ModelFacing {

    private ModelFacing() {
    }

    /** Rotates the pose stack around the block centre so model-local coordinates match {@code facing}. */
    public static void applyFacing(PoseStack poseStack, Direction facing) {
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-BlockFacing.blockstateYRotation(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);
    }
}
