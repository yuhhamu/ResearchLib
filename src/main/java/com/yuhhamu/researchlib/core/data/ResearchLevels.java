package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Locale;

/**
 * {@code levels} (design doc §71, F-7, 2026-09-10): the levelled / infinite research progression of
 * a {@link ResearchNode}, modelled on Factorio's own infinite technologies (Factorio Wiki
 * "Technologies": a levelled technology can be researched over and over, each level costs more than
 * the last, and an unbounded one carries an "∞" badge with the current level shown in its detail
 * panel).
 *
 * <p><b>Relationship with {@code science_pack_cost} (§42).</b> This record does not describe a cost
 * of its own - it is a <em>multiplier schedule</em> applied on top of the node's §42
 * {@link ResearchNode.ScienceProcessing}. One level of a levelled node is exactly one ordinary §42
 * research run: {@code times} synchronized cycles of {@code processing_ticks} each. Level <i>L</i>
 * (1-based) simply scales those two numbers by {@link #multiplierAt(int)}. A node therefore cannot
 * declare {@code levels} without {@code science_pack_cost} (enforced in
 * {@code ResearchNode#validate}); there is nothing for the schedule to scale otherwise, and the
 * legacy per-currency {@code cost} model has no notion of a repeatable run at all.</p>
 *
 * <p><b>Backward compatibility.</b> The field is optional everywhere. A node without {@code levels}
 * is a one-shot node exactly as before - {@link ResearchNode#isLevelled()} is false, every
 * {@code effective*} helper returns the raw §42 value, and no level is ever recorded for it.</p>
 *
 * <h3>JSON</h3>
 * <pre>{@code
 * "levels": {
 *   "max_level": 3,          // finite: >= 1. Omit together with "infinite": true.
 *   "infinite": false,       // default false; true = unbounded (Factorio's ∞ technologies)
 *   "scaling": "multiply",   // "multiply" (default, exponential) | "add" (linear)
 *   "factor": 1.5,           // multiply: cost x factor^(L-1); add: cost x (1 + factor*(L-1))
 *   "applies_to": "times"    // "times" (default) | "processing_ticks" | "both"
 * }
 * }</pre>
 *
 * <p><b>Why {@code factor} means the same thing in both modes.</b> In {@code multiply} mode it is
 * the per-level ratio ({@code 1.5} = "+50% each level, compounding"); in {@code add} mode it is the
 * per-level share of the <em>base</em> cost ({@code 0.5} = "+50% of the level-1 cost each level,
 * linearly"). Keeping it dimensionless in both modes means a modpack author picking between the two
 * curves does not also have to convert the number, and it makes {@code factor >= 1} /
 * {@code factor >= 0} the only bounds to check.</p>
 *
 * <p><b>Why {@code times} is the default target.</b> §42's cycle model consumes exactly one of each
 * required pack per cycle, so scaling {@code times} scales <em>the number of science packs a level
 * costs</em> - which is precisely what Factorio's infinite technologies scale. Scaling
 * {@code processing_ticks} instead would make each level slower without making it more expensive,
 * which is a different (and usually less interesting) knob; it is offered because a pack author may
 * want it, not because it is the natural reading of "the cost goes up".</p>
 */
public record ResearchLevels(int maxLevel, boolean infinite, ScalingMode scaling, double factor, ScalingTarget appliesTo) {

    /** Upper bound on a scaled {@code times}; a level that would cost more than this is clamped
     * (and is in any case unreachable in play). Guards {@code Math.pow} overflow at high levels. */
    public static final int MAX_SCALED_TIMES = 1_000_000;
    /** Upper bound on a scaled {@code processing_ticks} - one real hour per single cycle. */
    public static final int MAX_SCALED_TICKS = 72_000;

    /** How the per-level multiplier grows. */
    public enum ScalingMode {
        /** {@code multiplier(L) = factor^(L-1)} - Factorio's own exponential curve. */
        MULTIPLY,
        /** {@code multiplier(L) = 1 + factor*(L-1)} - linear growth, gentler at high levels. */
        ADD;

        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Which §42 number(s) the multiplier is applied to. */
    public enum ScalingTarget {
        TIMES, PROCESSING_TICKS, BOTH;

        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static <E extends Enum<E>> Codec<E> enumCodec(Class<E> type, java.util.function.Function<E, String> nameOf) {
        return Codec.STRING.comapFlatMap(
                s -> {
                    for (E value : type.getEnumConstants()) {
                        if (nameOf.apply(value).equals(s)) {
                            return DataResult.success(value);
                        }
                    }
                    // Deliberately an error, never a silent fallback to the default (§52): a typo in
                    // "scaling"/"applies_to" must reject the node with a logged message rather than
                    // quietly researching on a curve the author did not ask for.
                    return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": '" + s + "'");
                },
                nameOf::apply);
    }

    private static final Codec<ScalingMode> MODE_CODEC = enumCodec(ScalingMode.class, ScalingMode::serializedName);
    private static final Codec<ScalingTarget> TARGET_CODEC = enumCodec(ScalingTarget.class, ScalingTarget::serializedName);

    /**
     * §52 discipline applies inside this object too: every optional member uses
     * {@link StrictOptionalFieldCodec}, so {@code "scaling": "multipy"} (typo) or
     * {@code "factor": "1.5"} (string instead of number) fails the whole node with a logged error
     * instead of DFU's stock {@code optionalFieldOf} swallowing it and substituting the default.
     * {@code max_level} defaults to {@code 1}, which is only legal together with
     * {@code "infinite": true} - see {@code ResearchNode#validate}, which rejects a finite
     * progression that never declared a real maximum.
     */
    public static final Codec<ResearchLevels> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StrictOptionalFieldCodec.withDefault(Codec.INT, "max_level", 1).forGetter(ResearchLevels::maxLevel),
            StrictOptionalFieldCodec.withDefault(Codec.BOOL, "infinite", false).forGetter(ResearchLevels::infinite),
            StrictOptionalFieldCodec.withDefault(MODE_CODEC, "scaling", ScalingMode.MULTIPLY).forGetter(ResearchLevels::scaling),
            StrictOptionalFieldCodec.withDefault(Codec.DOUBLE, "factor", 1.0).forGetter(ResearchLevels::factor),
            StrictOptionalFieldCodec.withDefault(TARGET_CODEC, "applies_to", ScalingTarget.TIMES).forGetter(ResearchLevels::appliesTo)
    ).apply(instance, ResearchLevels::new));

    /** Validation shared by {@code ResearchNode#validate} and the editor validator - returns {@code
     * null} when this progression is well formed, or the reason it is not. */
    public String validationError() {
        if (infinite) {
            if (maxLevel != 1) {
                return "research_node 'levels' (design doc §71) cannot declare both 'infinite': true and a 'max_level' - an infinite progression has no maximum";
            }
        } else if (maxLevel < 1) {
            return "research_node 'levels.max_level' (design doc §71) must be >= 1 (use \"infinite\": true for an unbounded node)";
        }
        if (Double.isNaN(factor) || Double.isInfinite(factor)) {
            return "research_node 'levels.factor' (design doc §71) must be a finite number";
        }
        if (scaling == ScalingMode.MULTIPLY && factor < 1.0) {
            return "research_node 'levels.factor' (design doc §71) must be >= 1.0 in 'multiply' scaling - a level may not be cheaper than the one before it";
        }
        if (scaling == ScalingMode.ADD && factor < 0.0) {
            return "research_node 'levels.factor' (design doc §71) must be >= 0.0 in 'add' scaling - a level may not be cheaper than the one before it";
        }
        return null;
    }

    /** True while {@code level} (1-based) is a level this node still has. Always true when {@link #infinite()}. */
    public boolean hasLevel(int level) {
        return level >= 1 && (infinite || level <= maxLevel);
    }

    /** The last level, or {@code 0} for an infinite progression (which has none). */
    public int finalLevel() {
        return infinite ? 0 : maxLevel;
    }

    /** The cost multiplier for level {@code level} (1-based); level 1 is always exactly the base cost. */
    public double multiplierAt(int level) {
        int steps = Math.max(0, level - 1);
        if (steps == 0) {
            return 1.0;
        }
        return switch (scaling) {
            case MULTIPLY -> Math.pow(factor, steps);
            case ADD -> 1.0 + factor * steps;
        };
    }

    /** Base {@code science_pack_cost.times} scaled to {@code level}, clamped to a sane, non-zero range. */
    public int scaleTimes(int baseTimes, int level) {
        if (appliesTo == ScalingTarget.PROCESSING_TICKS) {
            return baseTimes;
        }
        return clamp(baseTimes * multiplierAt(level), MAX_SCALED_TIMES);
    }

    /** Base {@code science_pack_cost.processing_ticks} scaled to {@code level}, clamped likewise. */
    public int scaleProcessingTicks(int baseTicks, int level) {
        if (appliesTo == ScalingTarget.TIMES) {
            return baseTicks;
        }
        return clamp(baseTicks * multiplierAt(level), MAX_SCALED_TICKS);
    }

    /** {@code Math.round} with the NaN/±Infinity cases of a runaway {@code Math.pow} folded into the
     * clamp, so a level 400 of a x2 progression yields {@link #MAX_SCALED_TIMES} rather than a
     * negative int from an overflowing cast. */
    private static int clamp(double value, int max) {
        if (Double.isNaN(value)) {
            return 1;
        }
        long rounded = value >= max ? max : Math.round(value);
        return (int) Math.max(1L, Math.min(max, rounded));
    }
}
