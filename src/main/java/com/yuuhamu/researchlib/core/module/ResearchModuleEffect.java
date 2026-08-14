package com.yuuhamu.researchlib.core.module;

import java.util.Map;

/**
 * A module effect formula: given a module's tier, returns the modifier contributions it adds to
 * the stacking formulas in design doc §7.4. Registered by id via {@link ResearchModuleEffects}.
 */
public interface ResearchModuleEffect {
    Map<ModifierKey, Double> contributionsForTier(int tier);
}
