package com.yuhhamu.researchlib.core.module;

/**
 * Live server-config-backed coefficients for the built-in speed/productivity/efficiency module
 * formulas (design doc §7.4). Field defaults match the T1 baseline documented in §7.4; the config
 * layer (see {@code config} package) overwrites these on server start / config reload. No upper
 * bound is enforced here on purpose (§7.4: balance-side limits are the server admin's call; only
 * the values that consume these coefficients apply technical safety clamps).
 */
public final class ModuleCoefficients {

    public static volatile double speedBonusBase = 0.20;
    public static volatile double speedBonusPerTier = 0.15;
    public static volatile double speedPowerBonusBase = 0.50;
    public static volatile double speedPowerBonusPerTier = 0.10;

    public static volatile double productivityBonusBase = 0.04;
    public static volatile double productivityBonusPerTier = 0.03;
    public static volatile double productivitySpeedPenaltyBase = 0.05;
    public static volatile double productivitySpeedPenaltyPerTier = 0.05;
    public static volatile double productivityPowerBonusBase = 0.40;
    public static volatile double productivityPowerBonusPerTier = 0.20;

    public static volatile double efficiencyPowerReductionBase = 0.30;
    public static volatile double efficiencyPowerReductionPerTier = 0.10;

    private ModuleCoefficients() {
    }
}
