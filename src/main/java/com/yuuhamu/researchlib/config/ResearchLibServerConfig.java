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
    private static final ForgeConfigSpec.BooleanValue ENABLE_VANILLA_FURNACE_FAMILY_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_VANILLA_CAMPFIRE_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_VANILLA_STONECUTTER_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_VANILLA_SMITHING_TABLE_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_AE2_CRAFTING_TERMINAL_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_ELEMENT_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_ACTION_LOCK;

    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> FORCE_ENABLED_TREES;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> FORCE_DISABLED_TREES;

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

        ENABLE_VANILLA_FURNACE_FAMILY_LOCK = builder
                .comment("Mixin導入(design doc §12.5、2026-08-14)。trueの場合、かまど/溶鉱炉/燻製器のcanBurn"
                        + "(着火判定と調理完了判定の両方の呼び出し元)をMixinでゲートし、研究未完了のレシピの"
                        + "結果を実際に生成させない。ブロックを設置したプレイヤーのスコープをEntityPlaceEvent"
                        + "で記録し(VanillaStationScopeRegistry)、記録の無いブロック(この機能導入前から存在する"
                        + "ブロックやディスペンサー設置など)は制限しない(fail open)。falseで無効化。")
                .define("enable_vanilla_furnace_family_lock", true);

        ENABLE_VANILLA_CAMPFIRE_LOCK = builder
                .comment("Mixin導入(design doc §12.5、2026-08-14)。焚き火のcookTickは「開始を拒否する」ゲートが"
                        + "存在せず、末尾でのレシピ参照結果を@Redirectで差し替える方式のため、かまど系の修正より"
                        + "実装上の確度が低い(ビルド・実機検証待ち)。既定でfalse(無効)。有効化前に実際のビルド・"
                        + "起動・クラフト確認を推奨。")
                .define("enable_vanilla_campfire_lock", false);

        ENABLE_VANILLA_STONECUTTER_LOCK = builder
                .comment("Mixin導入(design doc §12.6、2026-08-14)。石切台のStonecutterMenu#setupResultSlot内の"
                        + "StonecutterRecipe#assemble呼び出しを@Redirectで差し替える。メニューはプレイヤーごとに"
                        + "毎回新規生成されるためplacerスコープ追跡は不要(コンストラクタ引数から直接プレイヤーを"
                        + "捕捉)。かまど系Mixinと同様に確度が高いため既定でtrue。")
                .define("enable_vanilla_stonecutter_lock", true);

        ENABLE_VANILLA_SMITHING_TABLE_LOCK = builder
                .comment("Mixin導入(design doc §12.6、2026-08-14)。鍛冶台のSmithingMenu#createResult内の"
                        + "SmithingRecipe#assemble呼び出しを@Redirectで差し替える。SmithingMenuの親クラス"
                        + "ItemCombinerMenuが既に保持しているplayerフィールドを@Shadowで参照するため、石切台と"
                        + "同様にplacerスコープ追跡は不要。確度が高いため既定でtrue。")
                .define("enable_vanilla_smithing_table_lock", true);

        ENABLE_AE2_CRAFTING_TERMINAL_LOCK = builder
                .comment("Mixin導入(design doc §12.8 Phase 3、2026-08-15)。AE2(Applied Energistics 2)のMEクラフト"
                        + "ターミナル/パターン端末経由のオートクラフトジョブ投入(appeng.menu.me.crafting."
                        + "CraftConfirmMenu#startJob)をゲートする。要求アイテムの結果と一致するゲート付き"
                        + "レシピが見つかり、かつプレイヤーのスコープでそのレシピが未解禁の場合のみジョブ開始を"
                        + "キャンセルする(ゲート対象外のアイテム・レシピと紐付かないパターンは常に許可、"
                        + "fail open)。AE2がロードされていない環境ではこのMixin自体が"
                        + "research_lib_ae2.mixins.json(required: false)によりロード時に安全にスキップされる。"
                        + "既定でtrue。")
                .define("enable_ae2_crafting_terminal_lock", true);

        ENABLE_ELEMENT_LOCK = builder
                .comment("design doc §14.3、2026-08-15。research_lib:elementで宣言されたアイテムの拾得"
                        + "(EntityItemPickupEvent)・使用(PlayerInteractEvent.RightClickItem)、ブロックの設置"
                        + "(BlockEvent.EntityPlaceEvent)をキャンセルする。3イベントいずれもjavap検証済みで"
                        + "Mixin不要。falseにすると要素ロック機能自体を無効化する(research_lib:recipe等"
                        + "他のLockTarget typeには影響しない)。既定でtrue。")
                .define("enable_element_lock", true);

        ENABLE_ACTION_LOCK = builder
                .comment("design doc §14.4/§14.8、2026-08-15。research_lib:actionのTier1(ネイティブ)5種"
                        + "(nether_portal_creation/animal_breeding/crop_planting/crop_harvest/bonemeal_use)"
                        + "をキャンセルする。5イベントいずれもjavap検証済みでMixin不要。ただし"
                        + "nether_portal_creationのみ、対応するBlockEvent.PortalSpawnEventがプレイヤー情報を"
                        + "一切持たないため、per_player_scope有効時やFTBチーム利用時はサーバー全体スコープで"
                        + "近似判定される既知の制約がある(ActionLockEventHandlerのJavadoc参照)。KubeJS経由の"
                        + "Tier2バインディング(ResearchLib.isActionLocked)には影響しない。既定でtrue。")
                .define("enable_action_lock", true);
        builder.pop();

        builder.comment(
                "研究ツリーの強制ON/OFF(design doc §13.1/§13.4/§13.9)。ワールド作成画面での選択(未実装)や"
                        + "/research treeコマンド(未実装)による明示設定より優先される。IDはresearch_treeのIDと"
                        + "一致するResourceLocation文字列(例: 'research_lib:main')。"
        ).push("tree_selection");
        FORCE_ENABLED_TREES = builder
                .comment("ここに列挙したツリーIDは常に有効になる(force_disabled_treesの方が優先)。")
                .defineList("force_enabled_trees", java.util.List.of(), o -> o instanceof String);
        FORCE_DISABLED_TREES = builder
                .comment("ここに列挙したツリーIDは常に無効になる(他の全設定に優先)。")
                .defineList("force_disabled_trees", java.util.List.of(), o -> o instanceof String);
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

    public static boolean enableVanillaFurnaceFamilyLock() {
        return ENABLE_VANILLA_FURNACE_FAMILY_LOCK.get();
    }

    public static boolean enableVanillaCampfireLock() {
        return ENABLE_VANILLA_CAMPFIRE_LOCK.get();
    }

    public static boolean enableVanillaStonecutterLock() {
        return ENABLE_VANILLA_STONECUTTER_LOCK.get();
    }

    public static boolean enableVanillaSmithingTableLock() {
        return ENABLE_VANILLA_SMITHING_TABLE_LOCK.get();
    }

    public static boolean enableAe2CraftingTerminalLock() {
        return ENABLE_AE2_CRAFTING_TERMINAL_LOCK.get();
    }

    public static boolean enableElementLock() {
        return ENABLE_ELEMENT_LOCK.get();
    }

    public static boolean enableActionLock() {
        return ENABLE_ACTION_LOCK.get();
    }

    public static java.util.List<? extends String> forceEnabledTrees() {
        return FORCE_ENABLED_TREES.get();
    }

    public static java.util.List<? extends String> forceDisabledTrees() {
        return FORCE_DISABLED_TREES.get();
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
