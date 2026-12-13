package com.yuhhamu.researchlib.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
import com.yuhhamu.researchlib.block.ResearchLabBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * LAB-A "rotating ring" animation (decision 2026-09-10). The static chassis is the ordinary baked
 * block model; this renderer draws the glowing core column (lit, full-bright and pulsing via its
 * animated texture while ACTIVE; dark otherwise) and the ring of pack holders that orbits it.
 *
 * <p>The ring shows the science packs that are actually inserted into the lab's input slots (the
 * block entity syncs their item ids, see {@link ResearchLabBlockEntity#clientDisplayPacks()}): one
 * holder per pack, spaced evenly around the core, each tinted with that pack's own image colour
 * ({@link PackColorCache}). With no packs inserted no ring is drawn at all.</p>
 *
 * <p>The ring spins while ACTIVE and coasts to a stop when research pauses, using a small
 * client-only angle/speed pair kept on the block entity so the motion is continuous across frames
 * without any server involvement.</p>
 */
public class ResearchLabRenderer implements BlockEntityRenderer<ResearchLabBlockEntity> {

    private static final float ACTIVE_SPEED_DEG_PER_SEC = 70f;
    private static final float ACCEL_DEG_PER_SEC2 = 120f;

    public ResearchLabRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ResearchLabBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ResearchLabBlock lab) || !lab.machineSpec().builtin() || be.getLevel() == null) {
            return;
        }
        Direction facing = state.getValue(ResearchLabBlock.FACING);
        boolean active = state.getValue(ResearchLabBlock.ACTIVE);

        // advance the client-only ring motion by the real elapsed time since the last frame
        double now = (be.getLevel().getGameTime() % 24000L) + partialTick;
        double last = be.clientRingLastTime();
        float dt = last < 0 || now < last ? 0f : (float) ((now - last) / 20.0);
        dt = Math.min(dt, 0.25f);
        float target = active ? ACTIVE_SPEED_DEG_PER_SEC : 0f;
        float speed = be.clientRingSpeed();
        if (speed < target) {
            speed = Math.min(target, speed + ACCEL_DEG_PER_SEC2 * dt);
        } else if (speed > target) {
            speed = Math.max(target, speed - ACCEL_DEG_PER_SEC2 * dt);
        }
        float angle = (be.clientRingAngle() + speed * dt) % 360f;
        be.setClientRingMotion(angle, speed, now);

        poseStack.pushPose();
        ModelFacing.applyFacing(poseStack, facing);

        // core column: lit and full-bright while researching
        if (active) {
            PartModels.render(poseStack, buffers, PartModels.LAB_CORE_ON, LightTexture.FULL_BRIGHT, packedOverlay);
        } else {
            PartModels.render(poseStack, buffers, PartModels.LAB_CORE_OFF, packedLight, packedOverlay);
        }

        // ring: one holder per inserted pack, evenly spaced, tinted with the pack's colour
        List<Item> packs = be.clientDisplayPacks();
        int count = packs.size();
        for (int i = 0; i < count; i++) {
            float holderAngle = angle + i * (360f / count);
            poseStack.pushPose();
            poseStack.translate(0.5, 0.0, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(holderAngle));
            poseStack.translate(-0.5, 0.0, -0.5);
            PartModels.render(poseStack, buffers, PartModels.LAB_ARM, packedLight, packedOverlay);
            int color = PackColorCache.colorOf(packs.get(i));
            float r = ((color >> 16) & 0xFF) / 255f;
            float g = ((color >> 8) & 0xFF) / 255f;
            float b = (color & 0xFF) / 255f;
            PartModels.render(poseStack, buffers, PartModels.LAB_PACK, r, g, b, packedLight, packedOverlay);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
