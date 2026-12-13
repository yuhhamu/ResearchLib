package com.yuhhamu.researchlib.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.block.ResearchBenchBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * DESK-A "writing desk" animation (decision 2026-09-10). The static desk is the ordinary baked
 * block model; this renderer draws the three parts that move: the sheet of paper (flips over
 * between pages), the quill (writes four ruled lines, then dips into the inkpot) and the ink lines
 * themselves (grow behind the nib). Everything is a pure function of world time, so no per-tick
 * sync is needed: the only state read from the block entity is the blockstate's ACTIVE flag
 * (someone has the GUI open and a cycle is running) and the synced QTE speed boost, which speeds
 * the writing up.
 *
 * <p>Model-local coordinates below are in 1/16 block units, authored facing SOUTH (+Z is the
 * side the player stands at); {@link ModelFacing#applyFacing} rotates them for the placed facing.</p>
 */
public class ResearchBenchRenderer implements BlockEntityRenderer<ResearchBenchBlockEntity> {

    private static final float[] LINES = {6.6f, 8.1f, 9.6f, 11.1f};
    private static final float LINE_START_X = 4.0f;
    private static final float LINE_LENGTH = 6.0f;
    private static final float PEN_Y = 12.45f;
    private static final float[] INKPOT_TIP = {13.2f, 13.65f, 11.5f};
    /** Seconds per full write→dip→flip cycle at base speed. */
    private static final float WRITE_SECONDS = 1.4f;
    private static final float RETURN_SECONDS = 0.35f;
    private static final float LINE_SECONDS = WRITE_SECONDS + RETURN_SECONDS;
    private static final float CYCLE_SECONDS = 4 * LINE_SECONDS + 0.5f + 0.4f + 0.7f + 0.5f;

    public ResearchBenchRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Pen state at a point in the cycle. */
    private static final class PenState {
        float tipX, tipY, tipZ;
        final float[] lineProgress = new float[4];
        float paperFlip;
        boolean dipped;
    }

    private static PenState idle() {
        PenState s = new PenState();
        s.tipX = INKPOT_TIP[0];
        s.tipY = 13.6f;
        s.tipZ = INKPOT_TIP[2];
        s.dipped = true;
        return s;
    }

    private static PenState at(float seconds) {
        PenState s = new PenState();
        float u = seconds % CYCLE_SECONDS;
        if (u < 4 * LINE_SECONDS) {
            int line = (int) (u / LINE_SECONDS);
            float k = u - line * LINE_SECONDS;
            for (int i = 0; i < line; i++) {
                s.lineProgress[i] = 1f;
            }
            if (k < WRITE_SECONDS) {
                float p = k / WRITE_SECONDS;
                s.lineProgress[line] = p;
                s.tipX = LINE_START_X + LINE_LENGTH * p;
                s.tipY = PEN_Y;
                s.tipZ = LINES[line] + 0.15f * (float) Math.sin(p * 38);
                return s;
            }
            s.lineProgress[line] = 1f;
            float p = (k - WRITE_SECONDS) / RETURN_SECONDS;
            float nextZ = LINES[Math.min(line + 1, 3)];
            s.tipX = LINE_START_X + LINE_LENGTH - LINE_LENGTH * p;
            s.tipY = PEN_Y + (float) Math.sin(p * Math.PI) * 1.2f;
            s.tipZ = LINES[line] + (nextZ - LINES[line]) * p;
            return s;
        }
        for (int i = 0; i < 4; i++) {
            s.lineProgress[i] = 1f;
        }
        float v = u - 4 * LINE_SECONDS;
        if (v < 0.5f) { // travel to the inkpot
            float p = v / 0.5f;
            s.tipX = LINE_START_X + LINE_LENGTH + 3.2f * p;
            s.tipY = PEN_Y + (float) Math.sin(p * Math.PI) * 1.6f + 1.2f * p;
            s.tipZ = LINES[3] + 0.4f * p;
            return s;
        }
        if (v < 0.9f) { // dip
            float p = (v - 0.5f) / 0.4f;
            s.tipX = INKPOT_TIP[0];
            s.tipY = INKPOT_TIP[1] - 0.6f * (float) Math.sin(p * Math.PI);
            s.tipZ = INKPOT_TIP[2];
            s.dipped = true;
            return s;
        }
        if (v < 1.6f) { // page flip while the pen rests in the pot
            float p = (v - 0.9f) / 0.7f;
            s.tipX = INKPOT_TIP[0];
            s.tipY = INKPOT_TIP[1];
            s.tipZ = INKPOT_TIP[2];
            s.dipped = true;
            s.paperFlip = (float) Math.sin(p * Math.PI) * -55f;
            for (int i = 0; i < 4; i++) {
                s.lineProgress[i] = 0f;
            }
            return s;
        }
        float p = (v - 1.6f) / 0.5f; // back to the first line
        for (int i = 0; i < 4; i++) {
            s.lineProgress[i] = 0f;
        }
        s.tipX = INKPOT_TIP[0] - (INKPOT_TIP[0] - LINE_START_X) * p;
        s.tipY = INKPOT_TIP[1] + (float) Math.sin(p * Math.PI) * 1.5f - (INKPOT_TIP[1] - PEN_Y) * p;
        s.tipZ = INKPOT_TIP[2] - (INKPOT_TIP[2] - LINES[0]) * p;
        return s;
    }

    @Override
    public void render(ResearchBenchBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ResearchBenchBlock bench) || !bench.machineSpec().builtin()) {
            return;
        }
        Direction facing = state.getValue(ResearchBenchBlock.FACING);
        boolean active = state.getValue(ResearchBenchBlock.ACTIVE);
        float speed = be.clientSpeedBoost() ? 1.5f : 1.0f;
        float seconds = be.getLevel() == null ? 0f
                : ((be.getLevel().getGameTime() % 24000L) + partialTick) / 20f * speed;
        PenState pen = active ? at(seconds) : idle();

        poseStack.pushPose();
        ModelFacing.applyFacing(poseStack, facing);

        // paper (rotates around its far edge, z = 5, y = 12, while flipping)
        poseStack.pushPose();
        if (pen.paperFlip != 0f) {
            poseStack.translate(0, 12 / 16f, 5 / 16f);
            poseStack.mulPose(Axis.XP.rotationDegrees(pen.paperFlip));
            poseStack.translate(0, -12 / 16f, -5 / 16f);
        }
        PartModels.render(poseStack, buffers, PartModels.BENCH_PAPER, packedLight, packedOverlay);
        // ink lines: the unit-length ink model scaled along x to the written length
        for (int i = 0; i < 4; i++) {
            float progress = pen.lineProgress[i];
            if (progress <= 0.02f) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(LINE_START_X / 16f, 12.3f / 16f, (LINES[i] - 0.2f) / 16f);
            poseStack.scale(LINE_LENGTH * progress, 1f, 1f);
            PartModels.render(poseStack, buffers, PartModels.BENCH_INK, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // quill: tip at the pen position, leaning back towards the writer and to the right
        poseStack.pushPose();
        poseStack.translate(pen.tipX / 16f, pen.tipY / 16f, pen.tipZ / 16f);
        float wobble = active && !pen.dipped ? 4f * (float) Math.sin(seconds * 30) : 0f;
        poseStack.mulPose(Axis.XP.rotationDegrees(35f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-25f + wobble));
        PartModels.render(poseStack, buffers, PartModels.BENCH_QUILL, packedLight, packedOverlay);
        poseStack.popPose();

        poseStack.popPose();
    }
}
