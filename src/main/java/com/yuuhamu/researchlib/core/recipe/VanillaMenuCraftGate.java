package com.yuuhamu.researchlib.core.recipe;

import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * The craft-gating decision consulted from {@code StonecutterMenuMixin} and {@code
 * SmithingMenuMixin} (design doc §12.6, 2026-08-14). Unlike the furnace-family/campfire Mixins
 * (which need {@code core.station.VanillaStationCraftGate} because {@code AbstractFurnaceBlockEntity}
 * / {@code CampfireBlockEntity} are tick-driven with no player context), the stonecutter and
 * smithing table are gated through their own {@code AbstractContainerMenu} subclass, which is
 * constructed fresh per-player every time that player opens the block and therefore already has a
 * reliable, no-tracking-needed reference to the interacting {@link Player} for its whole lifetime.
 * No placer-scope {@code SavedData} is needed here at all.
 */
public final class VanillaMenuCraftGate {

    public static boolean isLocked(Player player, ResourceLocation recipeId) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        ServerLevel overworld = serverPlayer.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(serverPlayer);
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId);
    }

    private VanillaMenuCraftGate() {
    }
}
