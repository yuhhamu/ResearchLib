package com.yuhhamu.researchlib.core.trigger;

/**
 * A Factorio-style "研究トリガー" (design doc §6.10, 2026-08-14; extended by §70/F-6, 2026-09-10): an
 * alternative to the currency-cost unlock system (§6.3/§6.4) where a research node instead unlocks
 * automatically the moment a player performs a matching action, independent of the
 * single-selection research queue. A {@code ResearchNode} declares at most one of {@code cost} or
 * {@code trigger}, never both (enforced by {@code ResearchNode#validate}).
 *
 * <p>§70 (F-6) widened {@code matches} from a bare {@code ItemStack} to {@link TriggerContext} so
 * non-item actions (mining a block, killing a mob, entering a dimension) can be expressed - see
 * that interface for why the dispatch is "every trigger sees every context" rather than
 * class-filtered.</p>
 */
public interface ResearchTriggerCondition {

    /** True if {@code context} (the action that just happened, server-side) satisfies this trigger. */
    boolean matches(TriggerContext context);

    TriggerConditionType<?> type();

    /**
     * §70 (F-6): translation key of the one-line hint shown on this node's card tooltip, badge
     * legend and detail panel in place of a progress bar. Overridden per trigger kind so the hint
     * actually names the action to perform ("mine the matching block") rather than the pre-F-6
     * craft/pickup-only wording; the default is the deliberately action-agnostic fallback used by
     * third-party trigger types that don't ship a string of their own.
     */
    default String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock";
    }
}
