package com.yuuhamu.researchlib.core.recipe;

import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Drives the vanilla crafting-table recipe lock via the {@code doLimitedCrafting} game rule
 * (design doc §12.1, corrected 2026-08-14). Vanilla already withholds a {@code CraftingMenu}'s
 * result-slot output for any recipe the interacting player has not "unlocked" (per-player, stored
 * server-side in {@code ServerPlayer#getRecipeBook()}) whenever this game rule is on — confirmed
 * against Mojang's own bug tracker (MC-143214: "The doLimitedCrafting gamerule does not affect
 * anything other than the crafting table"), so the 2x2/3x3 crafting-grid case needs no Mixin at
 * all. This corrects the original (2026-08-14, pre-correction) §12.1 conclusion that recipe-locking
 * a vanilla crafting station was categorically impossible without Mixin — that conclusion still
 * holds for furnace/smoker/blast furnace/campfire/stonecutter/smithing table/etc., which the same
 * bug report confirms do NOT respect this game rule (Mojang has not extended it beyond the
 * original crafting table).
 *
 * <p><b>§14.6 migration note:</b> the old {@code research_lib:unlock_recipe} unlock effect used to
 * call {@code ServerPlayer#awardRecipesByKey} directly and unconditionally from its own {@code
 * apply()}. Now that {@code research_lib:recipe} {@link com.yuuhamu.researchlib.core.lock.RecipeLockTarget}
 * is a purely declarative {@code locks}/{@code reveals} entry (no {@code apply()} of its own), that
 * job falls to {@code ModEventHandler#onResearchNodeUnlocked}, which re-syncs every online player in
 * the unlocking scope via {@link #syncPlayer} whenever any node unlocks - independent of which lock
 * targets it reveals. This is intentionally gated behind {@code enableVanillaCraftingTableLock()}
 * (unlike the old unconditional call): {@code awardRecipesByKey} only matters for the vanilla
 * crafting-table {@code doLimitedCrafting} gate and recipe-book UI (§12.1) - when that feature is
 * off, nothing is actually locked in the crafting table regardless, so there is nothing for it to
 * grant. This class covers the two gaps that alone leaves:</p>
 * <ol>
 *   <li>Every {@link CraftingRecipe} <em>not</em> gated by any research node (§12.2 — untracked
 *       recipes stay always-craftable by design) must be explicitly granted as a "baseline" so that
 *       turning the game rule on doesn't inadvertently lock down vanilla or other mods' recipes
 *       ResearchLib never intended to touch.</li>
 *   <li>A player who was offline when their scope unlocked a gated recipe never received that
 *       {@code awardRecipesByKey} call, so it must be re-applied on login from the scope's already
 *       persisted {@link ScopeProgress#unlockedNodes()}.</li>
 * </ol>
 *
 * <p><b>§14.6 update:</b> a gated recipe may now have more than one revealer node ({@link
 * ResearchRecipeIndex#revealersFor}, §14.2's partial-reveal semantics). The baseline re-sync below
 * grants a gated recipe the moment <em>any</em> of its revealer nodes is unlocked for this scope,
 * mirroring {@link ResearchLockedRecipeSupport#isRecipeUnlocked}'s OR-across-revealers logic.</p>
 *
 * <p>{@code awardRecipesByKey} is a no-op for recipes the player already knows, so calling
 * {@link #syncPlayer} is cheap and safe to call more than once (login, and again as a defensive
 * re-sync whenever {@code ResearchNodeUnlockedEvent} fires — see {@code ModEventHandler}).</p>
 */
public final class VanillaRecipeLockSync {

    public static void syncPlayer(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);

        List<ResourceLocation> toAward = new ArrayList<>();

        RecipeManager recipeManager = player.getServer().getRecipeManager();
        for (Recipe<?> recipe : recipeManager.getRecipes()) {
            if (recipe instanceof CraftingRecipe && !ResearchRecipeIndex.isGated(recipe.getId())) {
                toAward.add(recipe.getId());
            }
        }

        for (ResourceLocation recipeId : ResearchRecipeIndex.gatedRecipeIds()) {
            for (ResourceLocation revealerNodeId : ResearchRecipeIndex.revealersFor(recipeId)) {
                if (progress.unlockedNodes().contains(revealerNodeId)) {
                    toAward.add(recipeId);
                    break;
                }
            }
        }

        if (!toAward.isEmpty()) {
            player.awardRecipesByKey(toAward.toArray(new ResourceLocation[0]));
        }
    }

    private VanillaRecipeLockSync() {
    }
}
