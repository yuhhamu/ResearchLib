package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.network.LockStatusSyncPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server-side aggregation for the "ロック状況テスト/警告表示ツール" (design doc §28.4): builds
 * one {@link LockStatusSyncPacket} snapshot of every currently-gated recipe/element(item+block)/
 * action/brewing lock for a given scope, by enumerating each index's already-computed gated set
 * (§12/§14/§24.2.1's {@code ResearchRecipeIndex}/{@code ResearchElementIndex}/
 * {@code ResearchActionIndex}/{@code ResearchBrewingIndex}, rebuilt on every datapack reload,
 * {@code ModEventHandler#onDatapackSync}) and re-consulting each target's existing decision point
 * ({@link ResearchLockedRecipeSupport#isRecipeUnlocked}/{@link ElementLockSupport}/
 * {@link ActionLockSupport}/{@link BrewingLockSupport}) for {@code scopeKey}. <b>No new lock
 * judgement logic is introduced here</b> - this class only enumerates and re-reads results that
 * already exist (§28.4: "既存の判定結果を一覧化するだけ").
 */
public final class LockStatusQuery {

    public static LockStatusSyncPacket build(ServerLevel overworld, UUID scopeKey) {
        List<LockStatusSyncPacket.RecipeEntry> recipes = new ArrayList<>();
        for (ResourceLocation recipeId : sorted(ResearchRecipeIndex.gatedRecipeIds())) {
            boolean unlocked = ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId);
            recipes.add(new LockStatusSyncPacket.RecipeEntry(recipeId, unlocked, ResearchRecipeIndex.revealersFor(recipeId)));
        }

        List<LockStatusSyncPacket.ElementEntry> items = new ArrayList<>();
        for (ResourceLocation itemId : sorted(ResearchElementIndex.gatedItemIds())) {
            boolean locked = ElementLockSupport.isItemLocked(overworld, scopeKey, itemId);
            items.add(new LockStatusSyncPacket.ElementEntry(itemId, !locked, ResearchElementIndex.itemRevealersFor(itemId)));
        }

        List<LockStatusSyncPacket.ElementEntry> blocks = new ArrayList<>();
        for (ResourceLocation blockId : sorted(ResearchElementIndex.gatedBlockIds())) {
            boolean locked = ElementLockSupport.isBlockLocked(overworld, scopeKey, blockId);
            blocks.add(new LockStatusSyncPacket.ElementEntry(blockId, !locked, ResearchElementIndex.blockRevealersFor(blockId)));
        }

        List<LockStatusSyncPacket.ActionEntry> actions = new ArrayList<>();
        for (ResourceLocation actionId : sorted(ResearchActionIndex.gatedActionIds())) {
            boolean locked = ActionLockSupport.isActionLocked(overworld, scopeKey, actionId);
            actions.add(new LockStatusSyncPacket.ActionEntry(actionId, !locked, ResearchActionIndex.actionRevealersFor(actionId)));
        }

        List<LockStatusSyncPacket.BrewingEntry> brewing = new ArrayList<>();
        for (ResearchBrewingIndex.Match match : ResearchBrewingIndex.gatedMatches()) {
            boolean locked = BrewingLockSupport.isKeyLocked(overworld, scopeKey, match);
            List<ResourceLocation> revealers = ResearchBrewingIndex.revealersFor(match);
            brewing.add(new LockStatusSyncPacket.BrewingEntry(match.ingredient(), match.basePotion(), match.resultPotion(), !locked, revealers));
        }
        brewing.sort((a, b) -> a.ingredient().compareTo(b.ingredient()));

        return new LockStatusSyncPacket(recipes, items, blocks, actions, brewing);
    }

    private static List<ResourceLocation> sorted(java.util.Set<ResourceLocation> ids) {
        List<ResourceLocation> list = new ArrayList<>(ids);
        list.sort(ResourceLocation::compareTo);
        return list;
    }

    private LockStatusQuery() {
    }
}
