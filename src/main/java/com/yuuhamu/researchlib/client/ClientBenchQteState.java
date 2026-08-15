package com.yuuhamu.researchlib.client;

import net.minecraft.util.Mth;

/**
 * Client-side cache of the currently active research bench QTE ("crank timing challenge") window,
 * populated by {@code StartBenchQtePacket} and read each frame by {@code ResearchBenchScreen} to
 * draw the moving indicator and hit zone purely from the client's own (server-synced)
 * {@code Level#getGameTime()} - no further round-trips needed once the window has started.
 */
public final class ClientBenchQteState {

    private static volatile long startGameTime = Long.MIN_VALUE / 2;
    private static volatile int displayTicks = 0;
    private static volatile int hitStartTick = 0;
    private static volatile int hitEndTick = 0;

    public static void start(long startGameTime, int displayTicks, int hitStartTick, int hitEndTick) {
        ClientBenchQteState.startGameTime = startGameTime;
        ClientBenchQteState.displayTicks = displayTicks;
        ClientBenchQteState.hitStartTick = hitStartTick;
        ClientBenchQteState.hitEndTick = hitEndTick;
    }

    /** Whether a QTE window is currently on screen at the given (client) game time. */
    public static boolean isActive(long gameTime) {
        if (displayTicks <= 0) {
            return false;
        }
        long elapsed = gameTime - startGameTime;
        return elapsed >= 0 && elapsed < displayTicks;
    }

    /** Fraction (0..1, clamped) of the display window elapsed, for the moving indicator. */
    public static float progress(long gameTime, float partialTick) {
        float elapsed = (float) (gameTime - startGameTime) + partialTick;
        return Mth.clamp(elapsed / Math.max(1, displayTicks), 0.0F, 1.0F);
    }

    public static long startGameTime() {
        return startGameTime;
    }

    public static int displayTicks() {
        return displayTicks;
    }

    public static int hitStartTick() {
        return hitStartTick;
    }

    public static int hitEndTick() {
        return hitEndTick;
    }

    private ClientBenchQteState() {
    }
}
