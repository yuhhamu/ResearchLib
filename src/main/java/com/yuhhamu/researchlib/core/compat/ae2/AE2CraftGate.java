package com.yuhhamu.researchlib.core.compat.ae2;

import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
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
 *
 * <h3>§81 (2026-10-31) 既知の制約 - 意図的に塞いでいない穴</h3>
 *
 * <p>以下は「仕様上の限界」として明記するもので、バグ報告として再度上がってこないように
 * ここと {@code config} のコメント({@code enable_ae2_crafting_terminal_lock})の両方に残す。
 * 直さない理由は共通して「塞ごうとするとスコープが大きすぎる」こと -
 * {@code ICraftingPlan} の内部構造に深く依存することになり、かつ AE2ネットワーク全体の自動化を
 * 無言で停止させうる。</p>
 *
 * <ol>
 *   <li><b>中間生成物のロックは回避できる.</b> {@link #isLocked} は<b>最終的に要求されたアイテム</b>
 *       のゲート付きレシピしか見ない。中間生成物だけがゲートされていて最終成果物はゲートされて
 *       いない場合、最終成果物を要求すればロックされた中間生成物も含めて丸ごと自動生産される。
 *       厳密に塞ぎたいなら、最終成果物側にも {@code research_lib:recipe} ロックを宣言すること。</li>
 *   <li><b>Pattern Provider / crafting card 付き Export Bus からの自動要求はまったくゲートされない.</b>
 *       このゲートは {@code CraftConfirmMenu#startJob}(= プレイヤーが端末で「開始」を押す経路)
 *       にだけ掛かっている。ネットワーク内部から発行される要求はそのメニューを通らないため、
 *       一度パターンを設定してしまえば研究状態に関係なく動き続ける。</li>
 * </ol>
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
