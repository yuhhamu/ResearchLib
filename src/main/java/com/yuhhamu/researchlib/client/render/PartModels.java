package com.yuhhamu.researchlib.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;

/**
 * The animated sub-models of the bench/lab blocks. They are ordinary vanilla JSON block models
 * (so they share textures and Blockbench editing with the static base models) that are not
 * referenced by any blockstate file, which is why they have to be registered through
 * {@link ModelEvent.RegisterAdditional} to be baked at all; the renderers then draw them with the
 * block model renderer under whatever pose they need.
 */
public final class PartModels {

    public static final ResourceLocation BENCH_PAPER = part("research_bench_paper");
    public static final ResourceLocation BENCH_QUILL = part("research_bench_quill");
    public static final ResourceLocation BENCH_INK = part("research_bench_ink");
    public static final ResourceLocation LAB_CORE_ON = part("research_lab_core_on");
    public static final ResourceLocation LAB_CORE_OFF = part("research_lab_core_off");
    public static final ResourceLocation LAB_ARM = part("research_lab_arm");
    public static final ResourceLocation LAB_PACK = part("research_lab_pack");

    private static final ResourceLocation[] ALL = {
            BENCH_PAPER, BENCH_QUILL, BENCH_INK, LAB_CORE_ON, LAB_CORE_OFF, LAB_ARM, LAB_PACK
    };

    private PartModels() {
    }

    private static ResourceLocation part(String name) {
        return new ResourceLocation(ResearchLib.MODID, "block/" + name);
    }

    public static void onRegisterAdditional(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation location : ALL) {
            event.register(location);
        }
    }

    public static BakedModel get(ResourceLocation location) {
        return Minecraft.getInstance().getModelManager().getModel(location);
    }

    /** Draws a registered part model with the current pose, untinted. */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, ResourceLocation model, int packedLight, int packedOverlay) {
        render(poseStack, buffers, model, 1.0f, 1.0f, 1.0f, packedLight, packedOverlay);
    }

    /** Draws a registered part model with the current pose, multiplying every vertex colour by {@code r,g,b}. */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, ResourceLocation model,
                              float r, float g, float b, int packedLight, int packedOverlay) {
        RenderType renderType = RenderType.cutout();
        VertexConsumer consumer = buffers.getBuffer(renderType);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(
                poseStack.last(), consumer, null, get(model), r, g, b, packedLight, packedOverlay, ModelData.EMPTY, renderType);
    }
}
