package com.yuuhamu.researchlib.core.station;

import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Optional;
import java.util.UUID;

/**
 * The actual craft-gating decision consulted from {@code AbstractFurnaceBlockEntityMixin} and
 * {@code CampfireBlockEntityMixin} (design doc §12.5, Mixin introduction 2026-08-14). Reuses
 * {@link ResearchLockedRecipeSupport#isRecipeUnlocked} — the same gated-recipe/progress check the
 * vanilla-crafting-table path (§12.1) and the mod-owned-menu API already share — so "is this
 * recipe locked" logic lives in exactly one place.
 *
 * <p><b>Fails open by design</b> when the block has no recorded placer scope (see {@link
 * VanillaStationScopeRegistry}'s Javadoc): pre-existing blocks from before this feature and
 * dispenser-placed blocks are never restricted, since there is no player context to check against.
 * This mirrors the project's general stance (§12.1) that only recipes the tree explicitly gates, on
 * blocks this feature can actually attribute to a scope, are ever restricted — everything else
 * stays fully vanilla.</p>
 */
public final class VanillaStationCraftGate {

    public static boolean isLocked(BlockEntity blockEntity, ResourceLocation recipeId) {
        Level level = blockEntity.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!isEnabledFor(blockEntity)) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        Optional<UUID> scope = VanillaStationScopeStore.resolveScope(serverLevel, pos);
        if (scope.isEmpty()) {
            return false;
        }
        ServerLevel overworld = serverLevel.getServer().overworld();
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scope.get(), recipeId);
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
