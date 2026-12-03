package com.yuhhamu.researchlib.core.compat.vanilla;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.MachineCraftGate;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The vanilla-specific craft-gating decision consulted from {@code AbstractFurnaceBlockEntityMixin}
 * and {@code CampfireBlockEntityMixin} (design doc §12.5, Mixin introduction 2026-08-14).
 *
 * <p>Moved into {@code core.compat.vanilla} 2026-08-14 (design doc §12.7): this class is now a thin
 * wrapper that (1) checks the vanilla-specific config toggles
 * ({@code enable_vanilla_furnace_family_lock}/{@code enable_vanilla_campfire_lock}) and (2) delegates
 * the actual scope-lookup + lock decision to the mod-agnostic
 * {@link MachineCraftGate#isLocked(BlockEntity, ResourceLocation)}. This is the reference shape a
 * future per-mod compat (Mekanism, §12.8 planning, etc.) should follow: its own config check, then
 * delegate to the shared primitive — the shared primitive itself never needs to know which mod is
 * asking.</p>
 */
public final class VanillaStationCraftGate {

    /**
     * §81 (2026-10-31): 最初に {@link ResearchRecipeIndex#isGated} を見て、ゲート対象外なら即return。
     * この判定は {@code AbstractFurnaceBlockEntity#serverTick} から毎tick(点火中は {@code canBurn}
     * が2回)呼ばれるため、そのたびに BlockState取得 → instanceof → ForgeConfig参照 →
     * WhoPutItThere SavedData参照 → スコープ解決 → 進捗参照が走っていた。実際にゲートされている
     * レシピは全体のごく一部なので、この1回の Set ルックアップでほぼ全部が消える。
     */
    public static boolean isLocked(BlockEntity blockEntity, ResourceLocation recipeId) {
        if (!ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        if (!isEnabledFor(blockEntity)) {
            return false;
        }
        return MachineCraftGate.isLocked(blockEntity, recipeId);
    }

    private static boolean isEnabledFor(BlockEntity blockEntity) {
        if (VanillaStationBlocks.isCampfire(blockEntity.getBlockState().getBlock())) {
            return ResearchLibServerConfig.enableVanillaCampfireLock();
        }
        return ResearchLibServerConfig.enableVanillaFurnaceFamilyLock();
    }

    private VanillaStationCraftGate() {
    }
}
