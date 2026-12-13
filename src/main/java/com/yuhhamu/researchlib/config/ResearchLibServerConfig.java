package com.yuhhamu.researchlib.config;

import com.yuhhamu.researchlib.core.module.ModuleCoefficients;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server-side config: progress scope fallback mode (§6.5) and module coefficients (§7.4). No
 * upper bound is imposed on the module coefficients themselves (balance is the admin's call);
 * safety is instead enforced where the resulting values are consumed (see
 * {@code core.module}/{@code block} processing code).
 *
 * <p><b>§81 (2026-10-31)</b>: every module coefficient is now lower-bounded at {@code 0.0}. The
 * previous {@code -Double.MAX_VALUE} lower bound let an admin configure a negative speed bonus or a
 * power reduction above 100%, i.e. values for which the coefficient's own meaning breaks down
 * (research that never progresses, negative power draw) rather than merely aggressive balance.</p>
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
    private static final ForgeConfigSpec.BooleanValue ENABLE_BREWING_LOCK;
    private static final ForgeConfigSpec.BooleanValue ENABLE_GENERIC_MACHINE_LOCK;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GENERIC_LOCK_EXCLUDED_MODS;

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

        builder.comment("Who shares research progress.").push("progress_scope");
        PER_PLAYER_SCOPE = builder
                .comment("Used when FTB Teams is not installed. false = the whole server shares one progress (default). true = each player has their own progress.")
                .define("per_player_scope", false);
        builder.pop();

        builder.comment("Recipe locks on vanilla workstations, AE2 and other mods' machines.").push("crafting_lock");
        ENABLE_VANILLA_CRAFTING_TABLE_LOCK = builder
                .comment("Lock recipes in the vanilla crafting table and inventory grid. Turns on the doLimitedCrafting game rule at server start and keeps each player's recipe book in sync with their research. false = crafting recipes are not locked.")
                .define("enable_vanilla_crafting_table_lock", true);

        ENABLE_VANILLA_FURNACE_FAMILY_LOCK = builder
                .comment("Lock recipes in furnaces, blast furnaces and smokers. The block's placer (recorded by WhoPutItThere) decides whose research counts. A block with no recorded placer (village furnaces, blocks placed before this mod was installed) cannot make locked recipes; break it and place it again.")
                .define("enable_vanilla_furnace_family_lock", true);

        ENABLE_VANILLA_CAMPFIRE_LOCK = builder
                .comment("Lock campfire cooking recipes. Off by default.")
                .define("enable_vanilla_campfire_lock", false);

        ENABLE_VANILLA_STONECUTTER_LOCK = builder
                .comment("Lock stonecutter recipes for the player using it.")
                .define("enable_vanilla_stonecutter_lock", true);

        ENABLE_VANILLA_SMITHING_TABLE_LOCK = builder
                .comment("Lock smithing table recipes for the player using it.")
                .define("enable_vanilla_smithing_table_lock", true);

        ENABLE_AE2_CRAFTING_TERMINAL_LOCK = builder
                .comment("Recipe locks in AE2: autocrafting jobs (every recipe in the plan, from terminals and automation), the Crafting Terminal grid, the Inscriber, the Charger, the Entropy Manipulator and in-world transforms. Has no effect without AE2.")
                .define("enable_ae2_crafting_terminal_lock", true);

        ENABLE_ELEMENT_LOCK = builder
                .comment("Item and block locks (research_lib:element): using, picking up, equipping or attacking and mining with locked items, and placing, breaking or using locked blocks - each as the node asks.")
                .define("enable_element_lock", true);

        ENABLE_ACTION_LOCK = builder
                .comment("Action locks (research_lib:action): the built-in actions such as entering the Nether, breeding, planting, harvesting, bone meal, and the actions used by the bundled vanilla tree. Does not affect the KubeJS binding ResearchLib.isActionLocked.")
                .define("enable_action_lock", true);

        ENABLE_BREWING_LOCK = builder
                .comment("Brewing locks (research_lib:brewing). A brewing stand uses the research of the player who placed it.")
                .define("enable_brewing_lock", true);

        ENABLE_GENERIC_MACHINE_LOCK = builder
                .comment("Recipe locks in other mods' machines and workstations that look recipes up the standard way. A machine uses the research of the player who placed it; something a player crafts by hand (right-click, GUI) uses that player's research. Blocks in the block tag research_lib:generic_lock_exempt are left alone.")
                .define("enable_generic_machine_lock", true);

        GENERIC_LOCK_EXCLUDED_MODS = builder
                .comment("Mod IDs whose machines the generic lock leaves alone, e.g. ['create'].")
                .defineList("generic_lock_excluded_mods", java.util.List.of(), o -> o instanceof String);
        builder.pop();

        builder.comment("Force research trees on or off. Overrides the world-creation choice and /research tree. Use tree IDs such as 'research_lib:vanilla_progress'.").push("tree_selection");
        FORCE_ENABLED_TREES = builder
                .comment("Tree IDs listed here are always enabled (force_disabled_trees wins if a tree is in both).")
                .defineList("force_enabled_trees", java.util.List.of(), o -> o instanceof String);
        FORCE_DISABLED_TREES = builder
                .comment("Tree IDs listed here are always disabled (overrides everything else).")
                .defineList("force_disabled_trees", java.util.List.of(), o -> o instanceof String);
        builder.pop();

        builder.comment("Module effects. Each value is base + per_tier x (tier - 1). There is no upper limit; values cannot be negative.").push("module_coefficients");

        builder.push("speed_module");
        SPEED_BONUS_BASE = builder.defineInRange("speed_bonus_base", 0.20, 0.0, Double.MAX_VALUE);
        SPEED_BONUS_PER_TIER = builder.defineInRange("speed_bonus_per_tier", 0.15, 0.0, Double.MAX_VALUE);
        SPEED_POWER_BONUS_BASE = builder.defineInRange("speed_power_bonus_base", 0.50, 0.0, Double.MAX_VALUE);
        SPEED_POWER_BONUS_PER_TIER = builder.defineInRange("speed_power_bonus_per_tier", 0.10, 0.0, Double.MAX_VALUE);
        builder.pop();

        builder.push("productivity_module");
        PRODUCTIVITY_BONUS_BASE = builder.defineInRange("productivity_bonus_base", 0.04, 0.0, Double.MAX_VALUE);
        PRODUCTIVITY_BONUS_PER_TIER = builder.defineInRange("productivity_bonus_per_tier", 0.03, 0.0, Double.MAX_VALUE);
        PRODUCTIVITY_SPEED_PENALTY_BASE = builder.defineInRange("productivity_speed_penalty_base", 0.05, 0.0, Double.MAX_VALUE);
        PRODUCTIVITY_SPEED_PENALTY_PER_TIER = builder.defineInRange("productivity_speed_penalty_per_tier", 0.05, 0.0, Double.MAX_VALUE);
        PRODUCTIVITY_POWER_BONUS_BASE = builder.defineInRange("productivity_power_bonus_base", 0.40, 0.0, Double.MAX_VALUE);
        PRODUCTIVITY_POWER_BONUS_PER_TIER = builder.defineInRange("productivity_power_bonus_per_tier", 0.20, 0.0, Double.MAX_VALUE);
        builder.pop();

        builder.push("efficiency_module");
        EFFICIENCY_POWER_REDUCTION_BASE = builder.defineInRange("efficiency_power_reduction_base", 0.30, 0.0, Double.MAX_VALUE);
        EFFICIENCY_POWER_REDUCTION_PER_TIER = builder.defineInRange("efficiency_power_reduction_per_tier", 0.10, 0.0, Double.MAX_VALUE);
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

    public static boolean enableGenericMachineLock() {
        return SPEC.isLoaded() && ENABLE_GENERIC_MACHINE_LOCK.get();
    }

    public static java.util.List<? extends String> genericLockExcludedMods() {
        return SPEC.isLoaded() ? GENERIC_LOCK_EXCLUDED_MODS.get() : java.util.List.of();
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

    public static boolean enableBrewingLock() {
        return ENABLE_BREWING_LOCK.get();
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
