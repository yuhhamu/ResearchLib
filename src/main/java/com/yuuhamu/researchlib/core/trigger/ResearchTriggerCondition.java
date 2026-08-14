package com.yuuhamu.researchlib.core.trigger;

import net.minecraft.world.item.ItemStack;

/**
 * A Factorio-style "研究トリガー" (design doc §6.10, 2026-08-14): an alternative to the currency-cost
 * unlock system (§6.3/§6.4) where a research node instead unlocks automatically the moment a
 * player crafts/obtains a matching item, independent of the single-selection research queue.
 * A {@code ResearchNode} declares at most one of {@code cost} or {@code trigger}, never both
 * (enforced by {@code ResearchNode#validate}).
 */
public interface ResearchTriggerCondition {

    /** True if {@code stack} (the crafted/picked-up item) satisfies this trigger. */
    boolean matches(ItemStack stack);

    TriggerConditionType<?> type();
}
