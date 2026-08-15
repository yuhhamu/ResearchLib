package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.core.lock.LockTarget;
import com.yuuhamu.researchlib.core.lock.LockTargets;
import com.yuuhamu.researchlib.core.trigger.ResearchTriggerCondition;
import com.yuuhamu.researchlib.core.trigger.ResearchTriggerConditions;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffects;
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
        Optional<ResearchTriggerCondition> trigger,
        List<ResearchUnlockEffect> unlocks,
        List<LockTarget> locks,
        Optional<List<LockTarget>> reveals,
        DisplayInfo display
) {

    private static final Codec<ResearchNode> BASE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("prerequisites", List.of()).forGetter(ResearchNode::prerequisites),
            CostEntry.CODEC.listOf().optionalFieldOf("cost", List.of()).forGetter(ResearchNode::cost),
            ResearchTriggerConditions.CODEC.optionalFieldOf("trigger").forGetter(ResearchNode::trigger),
            ResearchUnlockEffects.CODEC.listOf().optionalFieldOf("unlocks", List.of()).forGetter(ResearchNode::unlocks),
            LockTargets.CODEC.listOf().optionalFieldOf("locks", List.of()).forGetter(ResearchNode::locks),
            LockTargets.CODEC.listOf().optionalFieldOf("reveals").forGetter(ResearchNode::reveals),
            DisplayInfo.CODEC.fieldOf("display").forGetter(ResearchNode::display)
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
        if (node.reveals().isPresent() && !node.locks().containsAll(node.reveals().get())) {
            return DataResult.error(() -> "research_node 'reveals' (design doc §14.2) must be a subset of 'locks' - every entry declared in 'reveals' must also appear in 'locks'");
        }
        return DataResult.success(node);
    }

    /** The lock targets this node actually releases on unlock - {@code reveals} if present, else all of {@code locks} (§14.2). */
    public List<LockTarget> effectiveReveals() {
        return reveals.orElse(locks);
    }

    public record CostEntry(ResourceLocation currency, long amount) {
        public static final Codec<CostEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("currency").forGetter(CostEntry::currency),
                Codec.LONG.fieldOf("amount").forGetter(CostEntry::amount)
        ).apply(instance, CostEntry::new));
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
