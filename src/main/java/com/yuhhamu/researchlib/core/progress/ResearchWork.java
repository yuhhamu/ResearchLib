package com.yuhhamu.researchlib.core.progress;

import com.yuhhamu.researchlib.core.data.ResearchLevels;

/**
 * §74 (2026-09-28, ユーザー要望「研究の進行システムを変更してください、今のままでは並列研究を行った時、
 * 各研究所が進行度を完全に共有できていません」): the units the shared research work pool is measured in.
 *
 * <p><b>Why this exists.</b> Before §74 the only thing a scope shared between machines was
 * {@code ScopeProgress.scienceCycles}, an <em>integer</em> count of finished {@code
 * science_pack_cost} cycles. Everything finer than that - the partially elapsed cycle - lived in
 * {@code ResearchLabBlockEntity.scienceCycleTicks} / {@code ResearchBenchBlockEntity
 * .progressAccumulator}, i.e. privately inside each machine. Two labs on the same research were
 * therefore not working on one shared bar at all; they were each running their own private cycle
 * timer and only meeting at integer boundaries. That is what the user observed, and it also made
 * every "the queue head changed" guard (§53, §71) throw away up to one whole cycle per machine.</p>
 *
 * <p><b>The replacement.</b> A single {@code work} number per (scope, node) is the authority, and
 * every machine simply pumps its per-tick contribution into it. Work is measured in <b>milli
 * base-ticks</b>: one tick of an unmodified machine is {@link #SCALE}. The sub-tick resolution is
 * what lets a speed module's 1.3x multiplier and the research bench's 1.5x QTE boost (§6.12) be
 * added exactly rather than rounded to whole ticks every tick - with a plain integer tick counter a
 * 1.3x lab would silently be a 1x lab. A node's whole cost is
 * {@code processing_ticks × times × SCALE}, which for the largest plausible node
 * (600 ticks × 10000 times) is 6e9 - comfortably inside a {@code long}.</p>
 */
public final class ResearchWork {

    /** Work produced by one tick of a machine running at the base (unmodified) speed. */
    public static final long SCALE = 1000L;

    /**
     * §81 (2026-10-31): the raw {@code processing_ticks} / {@code times} of a node WITHOUT
     * {@code levels} get the same ceilings a levelled node's scaled values already had
     * ({@link ResearchLevels#MAX_SCALED_TICKS} / {@link ResearchLevels#MAX_SCALED_TIMES}).
     *
     * <p>{@code ResearchNode#validate} only requires both to be {@code >= 1}, so
     * {@code "processing_ticks": 2000000000, "times": 2000000000} parsed fine and
     * {@code totalWork} overflowed a {@code long} into a NEGATIVE number - whereupon
     * {@code before + granted < total} was false on the very first tick and the node completed
     * instantly. Clamping here (rather than in the codec, which is another owner's file) also
     * covers a levelled node's level 1, where no scaling is applied at all.</p>
     */
    private static int clampTicks(int ticksPerUnit) {
        return Math.max(1, Math.min(ResearchLevels.MAX_SCALED_TICKS, ticksPerUnit));
    }

    /** §81: see {@link #clampTicks}. {@code times} may legitimately be 0 (nothing owed). */
    private static int clampTimes(int times) {
        return Math.max(0, Math.min(ResearchLevels.MAX_SCALED_TIMES, times));
    }

    /** Work that one full processing cycle ("unit", one simultaneous consumption of every required pack) costs. */
    public static long unitWork(int ticksPerUnit) {
        return clampTicks(ticksPerUnit) * SCALE;
    }

    /** Work that a whole level of a node costs: {@code processing_ticks × times}, in work units.
     * §81: both factors are clamped, so the product tops out at 72,000 × 1000 × 1,000,000 =
     * 7.2e13 - three orders of magnitude inside a {@code long}, and never negative. */
    public static long totalWork(int ticksPerUnit, int times) {
        return unitWork(ticksPerUnit) * clampTimes(times);
    }

    /** How many complete cycles {@code work} represents (the number the GUIs used to read straight
     * out of {@code scienceCycles}). */
    public static int cycles(long work, int ticksPerUnit) {
        long done = Math.max(0L, work) / unitWork(ticksPerUnit);
        return (int) Math.min(done, Integer.MAX_VALUE);
    }

    /** How far into the <em>current</em> cycle {@code work} is, 0..1 - the per-pack-slot bar Factorio
     * draws under each science pack. */
    public static double unitFraction(long work, int ticksPerUnit) {
        long unit = unitWork(ticksPerUnit);
        return (Math.max(0L, work) % unit) / (double) unit;
    }

    /** How many cycle boundaries a contribution of {@code amount} starting from {@code work} crosses
     * - i.e. how many sets of science packs the contributing machine now owes. */
    public static int boundariesCrossed(long work, long amount, int ticksPerUnit) {
        long unit = unitWork(ticksPerUnit);
        long before = Math.max(0L, work) / unit;
        long after = Math.max(0L, work + amount) / unit;
        return (int) Math.max(0L, after - before);
    }

    private ResearchWork() {
    }
}
