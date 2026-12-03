package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.core.lock.LockTarget;
import com.yuhhamu.researchlib.core.lock.LockTargets;
import com.yuhhamu.researchlib.core.trigger.ResearchTriggerCondition;
import com.yuhhamu.researchlib.core.trigger.ResearchTriggerConditions;
import com.yuhhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuhhamu.researchlib.core.unlock.ResearchUnlockEffects;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * data/&lt;namespace&gt;/research_node/&lt;id&gt;.json (design doc §6.2, trigger added §6.10,
 * {@code locks}/{@code reveals} added §14.2/§14.6 replacing the removed {@code
 * research_lib:unlock_recipe} unlock effect, {@code display.silent} added §15.3).
 *
 * <p>{@code locks} declares every {@link LockTarget} this node manages the lock state of (design
 * doc §14.2). {@code reveals}, if present, is the subset of {@code locks} actually released when
 * this node is unlocked - this supports a {@link LockTarget} (most commonly {@code
 * research_lib:recipe}) being declared by more than one node while only some of those nodes are the
 * ones that actually grant it (§14.2's partial-reveal semantics). When {@code reveals} is omitted,
 * every entry in {@code locks} is revealed - see {@link #effectiveReveals()}.</p>
 */
public record ResearchNode(
        List<ResourceLocation> prerequisites,
        List<CostEntry> cost,
        /** {@code science_pack_cost} (design doc §42, added 2026-08-19, replaces §41's per-pack
         * "seconds are pack-fixed, only try-count is per-node" model): when present, this node's
         * cost is a set of {@code research_conversion} packs that must ALL be inserted at once,
         * consumed 1-of-each per cycle, {@link ScienceProcessing#processingTicks()} ticks per cycle,
         * {@link ScienceProcessing#times()} cycles total to unlock - see {@link ScienceProcessing}.
         * Mutually exclusive with a non-empty {@code cost} and with {@code trigger} (validated
         * below), exactly like {@code cost}/{@code trigger} were already mutually exclusive. */
        Optional<ScienceProcessing> scienceCost,
        /** {@code levels} (design doc §71 / F-7, added 2026-09-10): when present, this node is a
         * Factorio-style levelled / infinite research - it can be completed over and over, each
         * level scaling the {@code science_pack_cost} above by {@link ResearchLevels#multiplierAt}.
         * Absent (the default, and the state of every node written before §71) means the node is
         * researched exactly once, i.e. a permanent single "level 1". Requires
         * {@code science_pack_cost} and is therefore mutually exclusive with {@code trigger} and the
         * legacy currency {@code cost} - see {@link #validate}. */
        Optional<ResearchLevels> levels,
        Optional<ResearchTriggerCondition> trigger,
        List<ResearchUnlockEffect> unlocks,
        List<LockTarget> locks,
        Optional<List<LockTarget>> reveals,
        DisplayInfo display,
        /** {@code tags} (§27.3, added 2026-08-17): free-form search/classification strings, independent of
         * the {@code prerequisites} tree structure - e.g. {@code ["food", "early_game"]}. Optional, defaults to
         * an empty list; matched by {@code ResearchTreeScreen#computeSearchMatches} alongside title/description. */
        List<String> tags,
        /** {@code position} (§82, added 2026-12-03): optional hand-placed coordinates on the shared tree
         * canvas, in the same integer slot units the auto-layout uses ({@code x} = horizontal slot, i.e.
         * {@link com.yuhhamu.researchlib.core.tree.ResearchTreeLayout.Position#row()}; {@code y} = depth
         * slot, i.e. {@code Position#column()}). Absent (the default and every node written before §82)
         * means "use the auto-layout result", so existing data is unchanged. Written only by the in-game
         * tree editor when a node is dragged; see {@code ResearchTreeLayout#compute}. */
        Optional<LayoutPosition> position
) {

    /**
     * §52 (2026-09-08): every optional gameplay-semantic field uses {@link StrictOptionalFieldCodec}
     * rather than DFU's {@code optionalFieldOf}, so a malformed entry (e.g. a {@code locks} element
     * that fails to decode) rejects the whole node with a logged error instead of being silently
     * replaced by the empty default - see that class's Javadoc for the incident this guards against.
     * {@code tags} stays lenient (purely cosmetic search metadata).
     */
    private static final Codec<ResearchNode> BASE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StrictOptionalFieldCodec.listOrEmpty(ResourceLocation.CODEC, "prerequisites").forGetter(ResearchNode::prerequisites),
            StrictOptionalFieldCodec.listOrEmpty(CostEntry.CODEC, "cost").forGetter(ResearchNode::cost),
            StrictOptionalFieldCodec.of(ScienceProcessing.CODEC, "science_pack_cost").forGetter(ResearchNode::scienceCost),
            StrictOptionalFieldCodec.of(ResearchLevels.CODEC, "levels").forGetter(ResearchNode::levels),
            StrictOptionalFieldCodec.of(ResearchTriggerConditions.CODEC, "trigger").forGetter(ResearchNode::trigger),
            StrictOptionalFieldCodec.listOrEmpty(ResearchUnlockEffects.CODEC, "unlocks").forGetter(ResearchNode::unlocks),
            StrictOptionalFieldCodec.listOrEmpty(LockTargets.CODEC, "locks").forGetter(ResearchNode::locks),
            StrictOptionalFieldCodec.of(LockTargets.CODEC.listOf(), "reveals").forGetter(ResearchNode::reveals),
            DisplayInfo.CODEC.fieldOf("display").forGetter(ResearchNode::display),
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(ResearchNode::tags),
            StrictOptionalFieldCodec.of(LayoutPosition.CODEC, "position").forGetter(ResearchNode::position)
    ).apply(instance, ResearchNode::new));

    /**
     * {@code cost} (§6.3/§6.4) and {@code trigger} (§6.10, Factorio-style craft/obtain unlocks) are
     * mutually exclusive per node (ユーザー確認、2026-08-14): a node unlocks either by accumulating
     * currency while selected, or the instant a matching trigger fires, never both.
     *
     * <p>{@code reveals} (§14.2), when present, must be a subset of {@code locks} - a node cannot
     * reveal a lock target it never declared managing.</p>
     */
    public static final Codec<ResearchNode> CODEC = BASE_CODEC.flatXmap(ResearchNode::validate, DataResult::success);

    private static DataResult<ResearchNode> validate(ResearchNode node) {
        if (!node.cost().isEmpty() && node.trigger().isPresent()) {
            return DataResult.error(() -> "research_node cannot declare both 'cost' and 'trigger' (design doc §6.10) - pick exactly one");
        }
        if (node.scienceCost().isPresent() && node.trigger().isPresent()) {
            return DataResult.error(() -> "research_node cannot declare both 'science_pack_cost' and 'trigger' (design doc §42) - pick exactly one");
        }
        if (node.scienceCost().isPresent() && !node.cost().isEmpty()) {
            return DataResult.error(() -> "research_node cannot declare both 'science_pack_cost' and 'cost' (design doc §42) - a node's science-pack cost is expressed entirely by 'science_pack_cost' now, 'cost' is only for legacy/manual currency costs");
        }
        if (node.scienceCost().isPresent()) {
            ScienceProcessing sp = node.scienceCost().get();
            if (sp.packs().isEmpty()) {
                return DataResult.error(() -> "research_node 'science_pack_cost.packs' (design doc §42) must not be empty");
            }
            // §53 (2026-09-08): a duplicate id would make one synchronized cycle shrink(1) the same
            // physical stack twice while only crediting one pack's worth of requirement.
            if (new java.util.HashSet<>(sp.packs()).size() != sp.packs().size()) {
                return DataResult.error(() -> "research_node 'science_pack_cost.packs' (design doc §42) must not list the same research_conversion twice");
            }
            if (sp.processingTicks() < 1) {
                return DataResult.error(() -> "research_node 'science_pack_cost.processing_ticks' (design doc §42) must be >= 1");
            }
            if (sp.times() < 1) {
                return DataResult.error(() -> "research_node 'science_pack_cost.times' (design doc §42) must be >= 1");
            }
            // §81 (2026-10-31): 生値にも levels 付きノードのスケール後と同じ上限を適用する。
            //
            // これまでは「>= 1」しか見ていなかったため、levels を持たないノードの
            // processing_ticks / times には実質的な上限が無く、
            // "processing_ticks": 2000000000, "times": 2000000000 が普通にロードできた。
            // ResearchWork.totalWork はこれを掛け算するので long を負にオーバーフローさせ、
            // 「before + granted < total」が初回tickで偽になって研究がその場で完了する、という
            // 一番たちの悪い壊れ方をしていた。上限値は ResearchLevels の MAX_SCALED_* を流用し、
            // 「レベル付きノードのスケール後に許される範囲」と生値の許容範囲を一致させる。
            if (sp.processingTicks() > ResearchLevels.MAX_SCALED_TICKS) {
                return DataResult.error(() -> "research_node 'science_pack_cost.processing_ticks' (design doc §42/§81) must be <= "
                        + ResearchLevels.MAX_SCALED_TICKS + " (1 real hour per cycle) - larger values overflow the work accumulator");
            }
            if (sp.times() > ResearchLevels.MAX_SCALED_TIMES) {
                return DataResult.error(() -> "research_node 'science_pack_cost.times' (design doc §42/§81) must be <= "
                        + ResearchLevels.MAX_SCALED_TIMES + " - larger values overflow the work accumulator");
            }
        }
        if (node.levels().isPresent()) {
            // §71 (F-7): a level IS one §42 run, so there has to be a run to repeat. Without this
            // check a `levels` block on a trigger node or a legacy currency-cost node would parse
            // fine and then do nothing at all - the exact class of silent breakage §52 exists to
            // stop, only one layer up from the codec.
            if (node.scienceCost().isEmpty()) {
                return DataResult.error(() -> "research_node 'levels' (design doc §71) requires 'science_pack_cost' - a level is one full science_pack_cost run, so there is nothing to repeat without it");
            }
            String levelError = node.levels().get().validationError();
            if (levelError != null) {
                return DataResult.error(() -> levelError);
            }
        }
        if (node.reveals().isPresent() && !node.locks().containsAll(node.reveals().get())) {
            return DataResult.error(() -> "research_node 'reveals' (design doc §14.2) must be a subset of 'locks' - every entry declared in 'reveals' must also appear in 'locks'");
        }
        return DataResult.success(node);
    }

    /** §71: true when this node is a levelled / infinite research rather than a one-shot node. */
    public boolean isLevelled() {
        return levels.isPresent();
    }

    /**
     * §71: the {@code science_pack_cost.times} actually owed for level {@code level} (1-based). For a
     * node without {@code levels} this is always the raw §42 value, whatever {@code level} says -
     * which is what makes every call site below able to ask for "the current level's cost"
     * unconditionally, with no branch of its own.
     */
    public int effectiveTimes(int level) {
        int base = scienceCost.map(ScienceProcessing::times).orElse(0);
        return levels.map(l -> l.scaleTimes(base, level)).orElse(base);
    }

    /** §71: the {@code science_pack_cost.processing_ticks} actually owed for level {@code level}; see {@link #effectiveTimes}. */
    public int effectiveProcessingTicks(int level) {
        int base = scienceCost.map(ScienceProcessing::processingTicks).orElse(0);
        return levels.map(l -> l.scaleProcessingTicks(base, level)).orElse(base);
    }

    /**
     * §71: does a level {@code completedLevels + 1} exist? A node without {@code levels} has exactly
     * one level, so this is {@code completedLevels == 0} for it - i.e. the pre-§71 "researchable
     * until unlocked, then done" behaviour falls straight out of the same expression.
     */
    public boolean hasLevelAfter(int completedLevels) {
        return levels.map(l -> l.hasLevel(completedLevels + 1)).orElse(completedLevels < 1);
    }

    /** The lock targets this node actually releases on unlock - {@code reveals} if present, else all of {@code locks} (§14.2). */
    public List<LockTarget> effectiveReveals() {
        return reveals.orElse(locks);
    }

    /**
     * §82: a hand-placed node position, in auto-layout slot units. Bounded so a hostile or corrupt file
     * cannot push a node out to a coordinate where pixel maths overflows.
     */
    public record LayoutPosition(int x, int y) {
        public static final int LIMIT = 4096;
        public static final Codec<LayoutPosition> CODEC = RecordCodecBuilder.<LayoutPosition>create(instance -> instance.group(
                Codec.intRange(-LIMIT, LIMIT).fieldOf("x").forGetter(LayoutPosition::x),
                Codec.intRange(-LIMIT, LIMIT).fieldOf("y").forGetter(LayoutPosition::y)
        ).apply(instance, LayoutPosition::new));
    }

    /**
     * {@code pack} (Factorio-style cost display, added 2026-08-16): the {@code research_conversion}
     * ID whose input item the client should show as this cost's "science pack" (design doc user
     * request: match Factorio's "N seconds x M times" cost line instead of the generic
     * "<have> / <amount> <currency name>" text). Optional and purely presentational - the amount
     * actually owed is always {@link #amount} of {@link #currency}; when absent (older data, or a
     * currency fed by more than one conversion with no single canonical one for display purposes),
     * the client falls back to the raw currency display.
     */
    public record CostEntry(ResourceLocation currency, long amount, Optional<ResourceLocation> pack) {
        public static final Codec<CostEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("currency").forGetter(CostEntry::currency),
                Codec.LONG.fieldOf("amount").forGetter(CostEntry::amount),
                ResourceLocation.CODEC.optionalFieldOf("pack").forGetter(CostEntry::pack)
        ).apply(instance, CostEntry::new));
    }

    /**
     * {@code science_pack_cost} (design doc §42, added 2026-08-19, replaces §41's design which
     * incorrectly treated each science pack's processing time as read-only/pack-specific data
     * copied off {@code research_conversion.processing_ticks}). Correct semantics (§42, ユーザー
     * 訂正): the processing time and the number of cycles are properties of the RESEARCH NODE, not
     * of the pack item - every pack in {@link #packs()} shares the same {@link #processingTicks()}/
     * {@link #times()}. A node using this field is only satisfiable once every pack in {@link
     * #packs()} is simultaneously available for consumption (research bench: only possible when
     * {@code packs} has exactly one entry, since the bench has a single input slot - design doc
     * §6.12; research lab: one input slot per loaded {@code research_conversion} already exists per
     * §6.7, so a multi-pack node is satisfiable there once every relevant slot holds a matching
     * item) - one cycle consumes exactly one of each pack in {@link #packs()} at once, takes {@link
     * #processingTicks()} ticks, and {@link #times()} such cycles complete the research.
     *
     * @param packs           the {@code research_conversion} ids this node requires - every one of
     *                        them must be inserted before any cycle can progress (design doc §42's
     *                        "全パック同時消費" requirement, modeled on Factorio's own research lab)
     * @param processingTicks ticks per cycle, shared by every pack in {@link #packs()} - NOT read
     *                        from the referenced {@code research_conversion}'s own {@code
     *                        processing_ticks} (that field is only meaningful for the legacy
     *                        currency-cost path now, see design doc §42)
     * @param times           number of cycles required to unlock this node
     */
    public record ScienceProcessing(List<ResourceLocation> packs, int processingTicks, int times) {
        public static final Codec<ScienceProcessing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.listOf().fieldOf("packs").forGetter(ScienceProcessing::packs),
                Codec.INT.fieldOf("processing_ticks").forGetter(ScienceProcessing::processingTicks),
                Codec.INT.fieldOf("times").forGetter(ScienceProcessing::times)
        ).apply(instance, ScienceProcessing::new));
    }

    /**
     * {@code silent} (§15.3, added 2026-08-15): when {@code true}, this node's unlock does not
     * trigger the default toast notification + sound (design doc §15.3 decision) - progress is
     * still recorded and every gating side effect still applies as normal, only the player-facing
     * unlock notification is suppressed. Intended for intermediate/auxiliary nodes with low
     * notification value, or when a modpack author has already wired up their own notification via
     * {@code fire_event} (an existing {@code ResearchUnlockEffect}).
     */
    public record DisplayInfo(
            String title,
            String description,
            ResourceLocation icon,
            ResourceLocation category,
            int sortHint,
            boolean silent
    ) {
        public static final Codec<DisplayInfo> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("title").forGetter(DisplayInfo::title),
                Codec.STRING.optionalFieldOf("description", "").forGetter(DisplayInfo::description),
                ResourceLocation.CODEC.fieldOf("icon").forGetter(DisplayInfo::icon),
                ResourceLocation.CODEC.fieldOf("category").forGetter(DisplayInfo::category),
                Codec.INT.optionalFieldOf("sort_hint", 0).forGetter(DisplayInfo::sortHint),
                Codec.BOOL.optionalFieldOf("silent", false).forGetter(DisplayInfo::silent)
        ).apply(instance, DisplayInfo::new));
    }
}
