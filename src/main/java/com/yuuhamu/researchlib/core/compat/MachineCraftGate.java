package com.yuuhamu.researchlib.core.compat;

import com.yuuhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Optional;
import java.util.UUID;

/**
 * The mod-agnostic craft-gating primitive (design doc §12.7, generalized 2026-08-14 from the
 * vanilla-only {@code VanillaStationCraftGate}, §12.5). Reuses
 * {@link ResearchLockedRecipeSupport#isRecipeUnlocked} — the same gated-recipe/progress check the
 * vanilla-crafting-table path (§12.1) and the mod-owned-menu API already share — so "is this recipe
 * locked" logic lives in exactly one place regardless of which mod's block is asking.
 *
 * <p><b>Deliberately does not read any config toggle itself.</b> Each compat module owns its own
 * enable/disable config (e.g. {@code enable_vanilla_furnace_family_lock}) and is responsible for
 * checking it before calling here — see {@code core.compat.vanilla.VanillaStationCraftGate} for the
 * reference wrapper shape a future per-mod compat (Mekanism, etc., §12.8 planning) should follow:
 * check its own config, then delegate to this class.</p>
 *
 * <p><b>Fails open by design</b> when the block has no recorded placer scope (see
 * {@link MachineScopeRegistry}'s Javadoc): pre-existing blocks from before this feature and
 * dispenser-placed blocks are never restricted, since there is no player context to check against.</p>
 */
public final class MachineCraftGate {

    /** For tick-driven {@link BlockEntity}s tracked via placer scope (§12.5/§12.7 pattern). */
    public static boolean isLocked(BlockEntity blockEntity, ResourceLocation recipeId) {
        Level level = blockEntity.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        Optional<UUID> scope = MachineScopeStore.resolveScope(serverLevel, pos);
        if (scope.isEmpty()) {
            return false;
        }
        return isLocked(scope.get(), serverLevel, recipeId);
    }

    /**
     * For compats that already have a resolved scope key directly (e.g. a per-player menu that
     * resolves scope from the interacting {@link net.minecraft.world.entity.player.Player} rather
     * than from block placer history — mirrors {@code core.recipe.VanillaMenuCraftGate}'s shape).
     */
    public static boolean isLocked(UUID scopeKey, ServerLevel serverLevel, ResourceLocation recipeId) {
        ServerLevel overworld = serverLevel.getServer().overworld();
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId);
    }

    private MachineCraftGate() {
    }
}
