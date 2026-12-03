package com.yuhhamu.researchlib.client;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * Client-side cache of the currently active research bench QTE ("crank timing challenge"),
 * populated by {@code StartBenchQtePacket} and read each frame by {@code ResearchBenchScreen} to
 * draw the approach (telegraph) phase, the moving indicator and the hit zone purely from the
 * client's own (server-synced) {@code Level#getGameTime()} - no further round-trips needed once the
 * challenge has been announced.
 *
 * <p>2026-09-11 (実機検証 FAIL 2件): the challenge now has two phases. {@link #isTelegraph(long)} is
 * the new lead-in - the bar and its hit zone are already visible (greyed) and a countdown runs, so
 * the player can get ready; {@link #isActive(long)} is the old window, the only phase in which a
 * crank click can score. {@link #recordResult(boolean)} carries the server's hit/miss verdict so the
 * GUI can say what happened - before it, a successful hit was completely invisible.</p>
 */
public final class ClientBenchQteState {

    /** How long (ms) the "成功/ミス" flash stays on screen after the server's verdict arrives. */
    private static final long RESULT_FLASH_MS = 1500L;

    /** Game time at which the telegraph (lead-in) phase started - on the CLIENT's clock once
     * {@link #rebase} has run (§93), on the server's clock until then. */
    private static volatile long telegraphGameTime = Long.MIN_VALUE / 2;
    /** §93: the server's own telegraph tick, as sent in {@code StartBenchQtePacket}. */
    private static volatile long serverTelegraphGameTime = Long.MIN_VALUE / 2;
    /** §93: whether {@link #telegraphGameTime} has been moved onto the client's clock yet. */
    private static volatile boolean rebased = false;
    private static volatile int leadTicks = 0;
    private static volatile int displayTicks = 0;
    private static volatile int hitStartTick = 0;
    private static volatile int hitEndTick = 0;

    private static volatile boolean lastResultHit = false;
    /** §93: the server judged a press for the current challenge - hit or miss, it is over. */
    private static volatile boolean resolved = false;
    private static volatile long lastResultShownUntilMs = 0L;

    /**
     * §81 (2026-10-31, レビュー「QTE状態がブロックエンティティ単位でなくグローバル static」):
     * which bench the cached challenge belongs to, or {@code null} for "no bench".
     *
     * <p>Without it, a challenge started at bench A was drawn by whichever bench GUI happened to be
     * open: Escape out of A mid-challenge, open B, and B's screen showed A's timing bar while Space
     * sent a crank to B - where the server has no window open, so every press scored a miss.</p>
     *
     * <p>{@code StartBenchQtePacket} carries no position and is not this change set's file to
     * extend, so the binding is taken from the client's own context: {@link #start} leaves it unset
     * and the open bench GUI claims it on its next frame ({@link #claimIfUnbound}). That is right in
     * practice because the server only starts a challenge for a bench that has a viewer ({@code
     * ResearchBenchMenu}'s viewer set), and that viewer is this player looking at that bench.</p>
     *
     * <p>Deliberately claimed by the screen rather than read here from {@code Minecraft#screen}:
     * this class is reached from the common {@code StartBenchQtePacket}, so it must not name a
     * client-only type like {@code ResearchBenchScreen} - on a dedicated server that is a class
     * that does not exist. Only {@link BlockPos} crosses the boundary.</p>
     *
     * <p>Known narrow race, recorded rather than papered over: a packet that arrives in the gap
     * between closing bench A and opening bench B is claimed by B. {@link #claimIfUnbound} only
     * claims a challenge that is still within its own display window, so the window for this is the
     * few seconds of one challenge, and B's own server-side bench has no window open - so the worst
     * case is the pre-§81 behaviour for one challenge instead of for every one.</p>
     */
    private static volatile BlockPos targetPos = null;

    public static void start(long telegraphGameTime, int leadTicks, int displayTicks, int hitStartTick, int hitEndTick) {
        ClientBenchQteState.telegraphGameTime = telegraphGameTime;
        ClientBenchQteState.serverTelegraphGameTime = telegraphGameTime;
        ClientBenchQteState.rebased = false;
        ClientBenchQteState.leadTicks = Math.max(0, leadTicks);
        ClientBenchQteState.displayTicks = displayTicks;
        ClientBenchQteState.hitStartTick = hitStartTick;
        ClientBenchQteState.hitEndTick = hitEndTick;
        // A brand-new challenge supersedes the previous one's verdict flash.
        ClientBenchQteState.lastResultShownUntilMs = 0L;
        ClientBenchQteState.resolved = false;
        // §81: a new challenge belongs to nobody until the open bench GUI claims it.
        ClientBenchQteState.targetPos = null;
    }

    /**
     * §93 (実機: クライアントの {@code Level#getGameTime()} がサーバーより大きくずれていると、バーが
     * 本当の受付時間とずれた時刻に出て、表示どおりに押しても判定されなかった): the first frame after a
     * challenge arrives moves it onto the client's own clock, so the bar starts when the packet
     * actually arrived, whatever the absolute offset between the two clocks is. Called by the open
     * bench GUI before anything reads the timing.
     */
    public static void rebase(long clientGameTime) {
        if (!rebased && displayTicks > 0) {
            telegraphGameTime = clientGameTime;
            rebased = true;
        }
    }

    /**
     * §93: converts a client tick into the server tick the press corresponds to, for
     * {@code CrankBenchPacket}: the server's telegraph tick plus how far into the challenge the
     * player was on screen. Before {@link #rebase} the clocks are assumed equal (the pre-§93
     * behaviour).
     */
    public static long toServerTime(long clientGameTime) {
        if (!rebased) {
            return clientGameTime;
        }
        return serverTelegraphGameTime + (clientGameTime - telegraphGameTime);
    }

    /**
     * §81: called by the open bench GUI each frame - takes ownership of a live-but-unclaimed
     * challenge. A challenge past its display window is never claimed, so a stale one cannot be
     * adopted by the next bench the player opens.
     */
    public static void claimIfUnbound(BlockPos pos, long gameTime) {
        if (targetPos == null && pos != null && isVisible(gameTime)) {
            targetPos = pos.immutable();
        }
    }

    /** §81: is the cached challenge the one for the bench at {@code pos}? */
    public static boolean isFor(BlockPos pos) {
        BlockPos bound = targetPos;
        return bound != null && pos != null && bound.equals(pos);
    }

    /**
     * §81: forgets the cached challenge entirely - called when the bench GUI closes
     * ({@code ResearchBenchScreen#removed}) and when the player leaves the world
     * ({@code ClientEventHandler}'s {@code LoggingOut} handler, §81's static-cache sweep).
     */
    public static void reset() {
        targetPos = null;
        telegraphGameTime = Long.MIN_VALUE / 2;
        serverTelegraphGameTime = Long.MIN_VALUE / 2;
        rebased = false;
        leadTicks = 0;
        displayTicks = 0;
        hitStartTick = 0;
        hitEndTick = 0;
        lastResultHit = false;
        lastResultShownUntilMs = 0L;
        resolved = false;
        resolved = false;
    }

    /** Records the server's verdict for one crank click ({@code BenchQteResultPacket}). */
    public static void recordResult(boolean hit) {
        lastResultHit = hit;
        lastResultShownUntilMs = System.currentTimeMillis() + RESULT_FLASH_MS;
        // §93 (「ミスしたら終了」): one press decides the challenge, so the bar and the Space button go
        // away with the verdict; only the 成功/ミス line stays for its flash.
        resolved = true;
    }

    public static boolean resultVisible() {
        return System.currentTimeMillis() < lastResultShownUntilMs;
    }

    public static boolean lastResultHit() {
        return lastResultHit;
    }

    /** Ticks elapsed since the telegraph started (may be negative if the packet arrived early). */
    private static long elapsed(long gameTime) {
        return gameTime - telegraphGameTime;
    }

    /** True during the lead-in: the challenge has been announced but the hit window has not opened. */
    public static boolean isTelegraph(long gameTime) {
        if (resolved || displayTicks <= 0 || leadTicks <= 0) {
            return false;
        }
        long e = elapsed(gameTime);
        return e >= 0 && e < leadTicks;
    }

    /** Whether the scoreable QTE window is currently on screen at the given (client) game time. */
    public static boolean isActive(long gameTime) {
        if (resolved || displayTicks <= 0) {
            return false;
        }
        long e = elapsed(gameTime);
        return e >= leadTicks && e < (long) leadTicks + displayTicks;
    }

    /** Telegraph or scoreable window - i.e. "is there anything to draw at all". */
    public static boolean isVisible(long gameTime) {
        return isTelegraph(gameTime) || isActive(gameTime);
    }

    /** Fraction (0..1, clamped) of the display window elapsed, for the moving indicator. */
    public static float progress(long gameTime, float partialTick) {
        float e = (float) (elapsed(gameTime) - leadTicks) + partialTick;
        return Mth.clamp(e / Math.max(1, displayTicks), 0.0F, 1.0F);
    }

    /** Fraction (0..1, clamped) of the lead-in elapsed, for the approach animation. */
    public static float telegraphProgress(long gameTime, float partialTick) {
        float e = (float) elapsed(gameTime) + partialTick;
        return Mth.clamp(e / Math.max(1, leadTicks), 0.0F, 1.0F);
    }

    /** Whole seconds left before the hit window opens (>= 1 while the telegraph is running). */
    public static int countdownSeconds(long gameTime) {
        long remaining = leadTicks - elapsed(gameTime);
        return (int) Math.max(1, (remaining + 19) / 20);
    }

    public static int leadTicks() {
        return leadTicks;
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
