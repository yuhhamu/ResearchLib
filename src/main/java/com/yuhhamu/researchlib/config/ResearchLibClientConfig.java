package com.yuhhamu.researchlib.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * §69 (F-3): client-only config for the research progress HUD.
 *
 * <p>Deliberately a separate {@code ModConfig.Type.CLIENT} spec rather than three more entries in
 * {@link ResearchLibServerConfig}: where the overlay is drawn, and whether it is drawn at all, is a
 * per-player display preference that must not be dictated by the server (a player whose HUD corner
 * is already occupied by another mod has to be able to move it on their own machine, and on a
 * dedicated server a SERVER-type spec lives in the world folder where they cannot reach it).</p>
 */
public final class ResearchLibClientConfig {

    /**
     * Where the HUD anchors. The right-hand corners are listed first because the top-right is the
     * default (design brief: "画面右上を基本"), but every corner is offered since the top-right is
     * also where vanilla stacks status-effect icons and where several HUD mods put their own
     * widgets.
     */
    public enum HudPosition {
        TOP_RIGHT,
        TOP_LEFT,
        BOTTOM_RIGHT,
        BOTTOM_LEFT
    }

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue HUD_ENABLED;
    private static final ForgeConfigSpec.EnumValue<HudPosition> HUD_POSITION;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_X;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_Y;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_ETA;
    private static final ForgeConfigSpec.BooleanValue LAB_SMOKE_PARTICLES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("Research progress HUD. Shows the research in progress in a corner of the screen.").push("hud");

        HUD_ENABLED = builder
                .comment("Show the HUD. false = never shown, even with the toggle key.")
                .define("enabled", true);

        HUD_POSITION = builder
                .comment("Screen corner: TOP_RIGHT (default), TOP_LEFT, BOTTOM_RIGHT or BOTTOM_LEFT. Change it if the HUD overlaps status effect icons or other mods.")
                .defineEnum("position", HudPosition.TOP_RIGHT);

        HUD_OFFSET_X = builder
                .comment("Extra horizontal offset in pixels (positive = right).")
                .defineInRange("offset_x", 0, -2000, 2000);

        HUD_OFFSET_Y = builder
                .comment("Extra vertical offset in pixels (positive = down).")
                .defineInRange("offset_y", 0, -2000, 2000);

        HUD_SHOW_ETA = builder
                .comment("Show the estimated time left in the HUD. The research tree screen shows it either way.")
                .define("show_eta", true);

        builder.pop();

        builder.comment("Block visuals.").push("visuals");
        LAB_SMOKE_PARTICLES = builder
                .comment("Smoke particles from the research lab's chimney while it is working.")
                .define("lab_smoke_particles", true);
        builder.pop();

        SPEC = builder.build();
    }

    public static boolean hudEnabled() {
        return HUD_ENABLED.get();
    }

    public static HudPosition hudPosition() {
        return HUD_POSITION.get();
    }

    public static int hudOffsetX() {
        return HUD_OFFSET_X.get();
    }

    public static int hudOffsetY() {
        return HUD_OFFSET_Y.get();
    }

    public static boolean hudShowEta() {
        return HUD_SHOW_ETA.get();
    }

    public static boolean labSmokeParticles() {
        return LAB_SMOKE_PARTICLES.get();
    }

    private ResearchLibClientConfig() {
    }
}
