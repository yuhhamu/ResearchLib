package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Handles the {@link ModKeyMappings#OPEN_RESEARCH_TREE} and
 * {@link ModKeyMappings#TOGGLE_RESEARCH_HUD} (§69, F-3) keybinds (design doc §6.4), and
 * (§81) clears the client's static research caches on leaving a world. */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEventHandler {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        while (ModKeyMappings.OPEN_RESEARCH_TREE.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new ResearchTreeScreen());
            }
        }
        // §69 (F-3): the HUD toggle. Feedback goes to the action bar (the same place vanilla
        // announces a toggled setting) because the HUD may well be invisible at that moment - if
        // nothing is being researched, toggling it "on" changes nothing on screen and a silent
        // keypress would read as a broken keybind.
        while (ModKeyMappings.TOGGLE_RESEARCH_HUD.consumeClick()) {
            boolean visible = ResearchHudOverlay.toggleVisibility();
            mc.gui.setOverlayMessage(Component.translatable(visible
                    ? "gui.research_lib.hud.toggled_on"
                    : "gui.research_lib.hud.toggled_off"), false);
        }
    }

    /**
     * §81 (2026-10-31, レビュー「ワールド離脱時にクライアント static キャッシュが
     * クリアされない」): every client-side research cache is dropped when the player disconnects.
     *
     * <p>There was no handler for this anywhere in the mod. All of this state is {@code static} - it
     * has to be, since the JEI plugin, the HUD overlay and the toast all read it without a world
     * reference - so none of it ended with the world that filled it. Leaving a world mid-research
     * and joining another showed the previous world's research in the HUD and the previous world's
     * lock badges in JEI for as long as it took the new server's first sync packet to arrive, which
     * on a dedicated server is long enough to read and act on.</p>
     *
     * <p>{@code LoggingOut} rather than {@code LoggingIn}: clearing on the way out means nothing can
     * be read stale in between, whereas clearing on the way in leaves the gap open for the whole
     * time the player sits on the title screen. Forge fires it for a single-player world exit too
     * (the integrated server's connection closes the same way), which is the case the reviewer hit.</p>
     */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientResearchTreeData.reset();
        ClientResearchProgress.reset();
        ClientResearchEta.reset();
        ClientBenchQteState.reset();
        ClientRecipeLockView.reset();
        ClientBrewingLockView.reset();
        ClientLockStatusData.reset();
        ClientEditorData.reset();
    }

    private ClientEventHandler() {
    }
}
