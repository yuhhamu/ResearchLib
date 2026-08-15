package com.yuuhamu.researchlib.core.compat.ae2;

import com.yuuhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.Optional;
import java.util.UUID;

/**
 * The craft-gating decision consulted from {@code CraftConfirmMenuMixin} (design doc §12.8 Phase 3,
 * 2026-08-15). Unlike the vanilla-station gates (§12.5/§12.6), AE2's ME crafting terminal / pattern
 * terminal never crafts through a {@link net.minecraft.world.item.crafting.Recipe} lookup on a
 * per-request basis the way a vanilla menu's result slot does - it plans and submits a
 * {@code ICraftingPlan} keyed by the requested {@code AEKey} (an item/fluid identity, not a recipe
 * id). This gate therefore works backwards from "what item is being requested" to "is there a
 * research-gated recipe that produces this item, and if so is it unlocked" via
 * {@link ResearchRecipeIndex#findGatedRecipeForResultItem} - deliberately scoped to just the
 * immediately requested item (not a full walk of the plan's intermediate sub-crafts, which would
 * require reaching into {@code ICraftingPlan}'s internal structure); this mirrors the same
 * single-recipe-lookup scope every other craft gate in this project uses (crafting table, furnace
 * family, stonecutter, smithing table all only ever gate the one recipe directly being invoked).
 */
public final class AE2CraftGate {

    /**
     * True if crafting {@code item} via AE2 autocrafting should be blocked for {@code player} right
     * now: a gated recipe producing {@code item} exists and is not yet unlocked for the player's
     * scope. An item with no gated recipe at all (the overwhelming majority of AE2-craftable items,
     * §12.1's opt-in principle) always returns {@code false} here - fail open.
     */
    public static boolean isLocked(ServerLevel overworld, ServerPlayer player, Item item) {
        Optional<ResourceLocation> recipeId = ResearchRecipeIndex.findGatedRecipeForResultItem(
                overworld.getRecipeManager(), overworld.registryAccess(), item);
        if (recipeId.isEmpty()) {
            return false;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId.get());
    }

    private AE2CraftGate() {
    }
}
