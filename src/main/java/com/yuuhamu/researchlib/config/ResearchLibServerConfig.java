package com.yuuhamu.researchlib.config;

import com.yuuhamu.researchlib.core.module.ModuleCoefficients;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server-side config: progress scope fallback mode (§6.5) and module coefficients (§7.4). No
 * upper bound is imposed on the module coefficients themselves (balance is the admin's call);
 * safety is instead enforced where the resulting values are consumed (see
 * {@code core.module}/{@code block} processing code).
 */
public final class ResearchLibServerConfig {

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue PER_PLAYER_SCOPE;

    private static final ForgeConfigSpec.BooleanValue ENABLE_VANILLA_CRAFTING_TABLE_LOCK;

    private static final ForgeConfigSpec.DoubleValue SPEED_BONUS_BASE;
    private static final ForgeConfigSpec.DoubleValue SPEED_BONUS_PER_TIER;
    private static final ForgeConfigSpec.DoubleValue SPEED_POWER_BONUS_BASE;
    private static final ForgeConfigSpec.DoubleValue SPEED_POWER_BONUS_PER_TIER;

    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_BONUS_BASE;
    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_BONUS_PER_TIER;
    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_SPEED_PENALTY_BASE;
    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_SPEED_PENALTY_PER_TIER;
    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_POWER_BONUS_BASE;
    private static final ForgeConfigSpec.DoubleValue PRODUCTIVITY_POWER_BONUS_PER_TIER;

    private static final ForgeConfigSpec.DoubleValue EFFICIENCY_POWER_REDUCTION_BASE;
    private static final ForgeConfigSpec.DoubleValue EFFICIENCY_POWER_REDUCTION_PER_TIER;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("進捗の保存スコープ設定(design doc §6.5)").push("progress_scope");
        PER_PLAYER_SCOPE = builder
                .comment("FTB Teams未検出時のフォールバック。false=サーバー全体共有(既定)、true=プレイヤーごとに個別進捗。")
                .define("per_player_scope", false);
        builder.pop();

        builder.comment(
                "バニラのクラフト台に対するレシピロック(design doc §12.1、2026-08-14修正決定)。"
                        + "doLimitedCraftingゲームルールは元々バニラのクラフト台(2x2/3x3グリッド)専用で、"
                        + "プレイヤーが未アンロックのレシピの結果を実際に受け取れなくする(Mojang課題"
                        + "MC-143214で確認、かまど等の他の作業台には効果が及ばない)。"
        ).push("crafting_lock");
        ENABLE_VANILLA_CRAFTING_TABLE_LOCK = builder
                .comment("trueの場合、サーバー起動時にdoLimitedCraftingゲームルールを強制的に有効化し、"
                        + "研究未完了としてゲートされたレシピをバニラのクラフト台でクラフト不可にする"
                        + "(VanillaRecipeLockSyncが研究進捗に応じてプレイヤーのレシピ帳を同期する)。"
                        + "falseにすると、このゲームルールの強制はしない(バニラのクラフト台のレシピロックは"
                        + "働かない)。ResearchLib所有ブロックのplacerスコープ制限には影響しない。")
                .define("enable_vanilla_crafting_table_lock", true);
        builder.pop();

        builder.comment(
                "モジュール係数(design doc §7.4)。バランス上の上限は設けない。数値そのものへの安全上限は設けず、"
                        + "計算結果側(tick数floor/エネルギーAPIのint範囲/通貨プールのlong範囲)でクランプする。"
        ).push("module_coefficients");

        builder.push("speed_module");
        SPEED_BONUS_BASE = builder.defineInRange("speed_bonus_base", 0.20, -Double.MAX_VALUE, Double.MAX_VALUE);
        SPEED_BONUS_PER_TIER = builder.defineInRange("speed_bonus_per_tier", 0.15, -Double.MAX_VALUE, Double.MAX_VALUE);
        SPEED_POWER_BONUS_BASE = builder.defineInRange("speed_power_bonus_base", 0.50, -Double.MAX_VALUE, Double.MAX_VALUE);
        SPEED_POWER_BONUS_PER_TIER = builder.defineInRange("speed_power_bonus_per_tier", 0.10, -Double.MAX_VALUE, Double.MAX_VALUE);
        builder.pop();

        builder.push("productivity_module");
        PRODUCTIVITY_BONUS_BASE = builder.defineInRange("productivity_bonus_base", 0.04, -Double.MAX_VALUE, Double.MAX_VALUE);
        PRODUCTIVITY_BONUS_PER_TIER = builder.defineInRange("productivity_bonus_per_tier", 0.03, -Double.MAX_VALUE, Double.MAX_VALUE);
        PRODUCTIVITY_SPEED_PENALTY_BASE = builder.defineInRange("productivity_speed_penalty_base", 0.05, -Double.MAX_VALUE, Double.MAX_VALUE);
        PRODUCTIVITY_SPEED_PENALTY_PER_TIER = builder.defineInRange("productivity_speed_penalty_per_tier", 0.05, -Double.MAX_VALUE, Double.MAX_VALUE);
        PRODUCTIVITY_POWER_BONUS_BASE = builder.defineInRange("productivity_power_bonus_base", 0.40, -Double.MAX_VALUE, Double.MAX_VALUE);
        PRODUCTIVITY_POWER_BONUS_PER_TIER = builder.defineInRange("productivity_power_bonus_per_tier", 0.20, -Double.MAX_VALUE, Double.MAX_VALUE);
        builder.pop();

        builder.push("efficiency_module");
        EFFICIENCY_POWER_REDUCTION_BASE = builder.defineInRange("efficiency_power_reduction_base", 0.30, -Double.MAX_VALUE, Double.MAX_VALUE);
        EFFICIENCY_POWER_REDUCTION_PER_TIER = builder.defineInRange("efficiency_power_reduction_per_tier", 0.10, -Double.MAX_VALUE, Double.MAX_VALUE);
        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    public static boolean perPlayerScope() {
        return PER_PLAYER_SCOPE.get();
    }

    public static boolean enableVanillaCraftingTableLock() {
        return ENABLE_VANILLA_CRAFTING_TABLE_LOCK.get();
    }

    /** Copies current config values into {@link ModuleCoefficients}; call on config load/reload. */
    public static void applyToModuleCoefficients() {
        ModuleCoefficients.speedBonusBase = SPEED_BONUS_BASE.get();
        ModuleCoefficients.speedBonusPerTier = SPEED_BONUS_PER_TIER.get();
        ModuleCoefficients.speedPowerBonusBase = SPEED_POWER_BONUS_BASE.get();
        ModuleCoefficients.speedPowerBonusPerTier = SPEED_POWER_BONUS_PER_TIER.get();

        ModuleCoefficients.productivityBonusBase = PRODUCTIVITY_BONUS_BASE.get();
        ModuleCoefficients.productivityBonusPerTier = PRODUCTIVITY_BONUS_PER_TIER.get();
        ModuleCoefficients.productivitySpeedPenaltyBase = PRODUCTIVITY_SPEED_PENALTY_BASE.get();
        ModuleCoefficients.productivitySpeedPenaltyPerTier = PRODUCTIVITY_SPEED_PENALTY_PER_TIER.get();
        ModuleCoefficients.productivityPowerBonusBase = PRODUCTIVITY_POWER_BONUS_BASE.get();
        ModuleCoefficients.productivityPowerBonusPerTier = PRODUCTIVITY_POWER_BONUS_PER_TIER.get();

        ModuleCoefficients.efficiencyPowerReductionBase = EFFICIENCY_POWER_REDUCTION_BASE.get();
        ModuleCoefficients.efficiencyPowerReductionPerTier = EFFICIENCY_POWER_REDUCTION_PER_TIER.get();
    }

    private ResearchLibServerConfig() {
    }
}
