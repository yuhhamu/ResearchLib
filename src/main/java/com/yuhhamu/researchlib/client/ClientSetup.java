package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.client.render.PackColorCache;
import com.yuhhamu.researchlib.client.render.PartModels;
import com.yuhhamu.researchlib.client.render.ResearchBenchRenderer;
import com.yuhhamu.researchlib.client.render.ResearchLabRenderer;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import com.yuhhamu.researchlib.registry.ModMenuTypes;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-side setup entry point (design doc §6.4/§6.7 GUIs). */
public final class ClientSetup {

    private ClientSetup() {
    }

    public static void init(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ModMenuTypes.RESEARCH_LAB.get(), ResearchLabScreen::new));
        event.enqueueWork(() -> MenuScreens.register(ModMenuTypes.RESEARCH_BENCH.get(), ResearchBenchScreen::new));
    }

    /** Block model animation (2026-09-10): the bench/lab renderers draw the moving parts of the models. */
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.RESEARCH_BENCH.get(), ResearchBenchRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RESEARCH_LAB.get(), ResearchLabRenderer::new);
    }

    /** Registers the renderer-only sub-models so they are baked (they are not referenced by any blockstate). */
    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        PartModels.onRegisterAdditional(event);
    }

    /** Sprites may change on a resource reload, so the sampled pack colours are dropped with them. */
    public static void onBakingCompleted(ModelEvent.BakingCompleted event) {
        PackColorCache.clear();
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ModKeyMappings.OPEN_RESEARCH_TREE);
        event.register(ModKeyMappings.TOGGLE_RESEARCH_HUD); // §69 (F-3)
    }

    /**
     * §69 (F-3): registers the research progress HUD into Forge's overlay stack, immediately above
     * the vanilla boss health bars. That slot was chosen deliberately: the boss bar is the one
     * vanilla element that occupies the top of the screen full-width, so ordering our overlay after
     * it means a boss bar never paints over the research HUD (the HUD can still be moved out of the
     * way entirely with the {@code position}/{@code offset_*} client config options).
     */
    public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), ResearchHudOverlay.ID, ResearchHudOverlay.INSTANCE);
    }

    /** §84: the durability bar of a partly-used science pack, on every item that can carry it. */
    public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        PackWearDecorator.register(event);
    }
}
