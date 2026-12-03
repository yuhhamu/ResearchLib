package com.yuhhamu.researchlib.core.module;

import java.util.Map;

/** Built-in speed/productivity/efficiency module effect formulas (design doc §7.4). */
public final class BuiltinModuleEffects {

    public static final ResearchModuleEffect SPEED = tier -> Map.of(
            ModifierKey.SPEED_BONUS, ModuleCoefficients.speedBonusBase + ModuleCoefficients.speedBonusPerTier * (tier - 1),
            ModifierKey.SPEED_POWER_BONUS, ModuleCoefficients.speedPowerBonusBase + ModuleCoefficients.speedPowerBonusPerTier * (tier - 1)
    );

    public static final ResearchModuleEffect PRODUCTIVITY = tier -> Map.of(
            ModifierKey.PRODUCTIVITY_BONUS, ModuleCoefficients.productivityBonusBase + ModuleCoefficients.productivityBonusPerTier * (tier - 1),
            ModifierKey.PRODUCTIVITY_SPEED_PENALTY, ModuleCoefficients.productivitySpeedPenaltyBase + ModuleCoefficients.productivitySpeedPenaltyPerTier * (tier - 1),
            ModifierKey.PRODUCTIVITY_POWER_BONUS, ModuleCoefficients.productivityPowerBonusBase + ModuleCoefficients.productivityPowerBonusPerTier * (tier - 1)
    );

    public static final ResearchModuleEffect EFFICIENCY = tier -> Map.of(
            ModifierKey.EFFICIENCY_POWER_REDUCTION, ModuleCoefficients.efficiencyPowerReductionBase + ModuleCoefficients.efficiencyPowerReductionPerTier * (tier - 1)
    );

    private BuiltinModuleEffects() {
    }
}
