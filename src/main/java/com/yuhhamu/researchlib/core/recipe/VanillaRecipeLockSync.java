package com.yuhhamu.researchlib.core.recipe;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.slf4j.Logger;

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
 * apply()}. Now that {@code research_lib:recipe} {@link com.yuhhamu.researchlib.core.lock.RecipeLockTarget}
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

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * §81 (2026-10-31): 「どの研究ノードにもゲートされていないクラフトレシピID」のキャッシュ。
     *
     * <p>{@link #doSyncPlayer} は以前、毎回 {@code RecipeManager#getRecipes()} を全走査して
     * この一覧を作り直していた。大型modpackでは1〜3万件あり、しかもこれが
     * {@code ResearchNodeUnlockedEvent} ごとに<b>同スコープの全オンラインプレイヤー分</b>
     * (さらにログイン時・{@code /reload}時・レシピ報酬付きadvancement獲得時にも)走っていた。
     * 内容が変わるのはレシピ自体が再ロードされたときか、ゲート集合が変わったときだけなので、
     * {@code LockIndices#rebuildAll} のタイミングで1回だけ作り直せば足りる。</p>
     */
    private static volatile List<ResourceLocation> ungatedCraftingRecipeIds = List.of();

    /**
     * §81: {@link #ungatedCraftingRecipeIds} を作り直す。必ず {@code ResearchRecipeIndex#rebuild}
     * の<b>後</b>に呼ぶこと({@code LockIndices#rebuildAll} が両方の順序を持っている)。
     */
    public static void rebuildUngatedCraftingCache(MinecraftServer server) {
        List<ResourceLocation> ungated = new ArrayList<>();
        for (Recipe<?> recipe : server.getRecipeManager().getRecipes()) {
            if (recipe instanceof CraftingRecipe && !ResearchRecipeIndex.isGated(recipe.getId())) {
                ungated.add(recipe.getId());
            }
        }
        ungatedCraftingRecipeIds = List.copyOf(ungated);
        LOGGER.debug("research_lib: ungated crafting-recipe baseline cached ({} recipes)", ungated.size());
    }

    /**
     * §52 (2026-09-08): now also <b>revokes</b> every gated recipe whose revealer nodes are all still
     * locked for this player's scope ({@link ServerPlayer#resetRecipes}). The {@code doLimitedCrafting}
     * gate is only as good as the recipe book's contents, and the recipe book gets populated by
     * more than just this class:
     * <ul>
     *   <li>vanilla's own {@code recipes/*} advancements award a recipe the moment the player merely
     *       holds one of its ingredients ({@code has_iron_ingot} → {@code minecraft:bucket}, etc.) -
     *       in creative mode that is any item taken from the creative inventory;</li>
     *   <li>worlds created while the §52 codec bug was live had <em>every</em> crafting recipe
     *       awarded as "untracked baseline" on first login, and a recipe book entry persists in
     *       playerdata forever unless something removes it;</li>
     *   <li>datapack changes can start gating a recipe the player already knew.</li>
     * </ul>
     * Re-running this sync (login, node unlock, and - new in §52 - after any advancement that
     * rewards recipes, see {@code ModEventHandler#onAdvancementEarned}) therefore converges the recipe
     * book to exactly "baseline + unlocked" on every call. {@code awardRecipesByKey}/{@code
     * resetRecipes} are both no-ops for entries already in the desired state, so this stays cheap.
     */
    public static void syncPlayer(ServerPlayer player) {
        // Re-entrancy guard: awardRecipes fires RECIPE_UNLOCKED → recipes/* advancement →
        // AdvancementEarnEvent → (ModEventHandler) syncPlayer again. The nested call would compute
        // the identical target state, so it is pure redundant work - skip it.
        if (SYNCING.get()) {
            return;
        }
        SYNCING.set(Boolean.TRUE);
        try {
            doSyncPlayer(player);
        } finally {
            SYNCING.set(Boolean.FALSE);
        }
    }

    private static final ThreadLocal<Boolean> SYNCING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static void doSyncPlayer(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);

        // §81: ゲート対象外レシピの一覧はキャッシュから(全レシピ走査はしない - フィールドのJavadoc参照)。
        List<ResourceLocation> toAward = new ArrayList<>(ungatedCraftingRecipeIds);
        List<Recipe<?>> toRevoke = new ArrayList<>();

        RecipeManager recipeManager = player.getServer().getRecipeManager();

        for (ResourceLocation recipeId : ResearchRecipeIndex.gatedRecipeIds()) {
            boolean unlocked = false;
            for (ResourceLocation revealerNodeId : ResearchRecipeIndex.revealersFor(recipeId)) {
                if (progress.unlockedNodes().contains(revealerNodeId)) {
                    unlocked = true;
                    break;
                }
            }
            if (unlocked) {
                toAward.add(recipeId);
            } else {
                recipeManager.byKey(recipeId).ifPresent(toRevoke::add);
            }
        }

        int awarded = 0;
        int revoked = 0;
        if (!toAward.isEmpty()) {
            awarded = player.awardRecipes(resolve(recipeManager, toAward));
        }
        if (!toRevoke.isEmpty()) {
            revoked = player.resetRecipes(toRevoke);
        }
        if (awarded > 0 || revoked > 0) {
            LOGGER.debug("research_lib: recipe-book lock sync for {} (scope {}): gated={} awarded(new)={} revoked(new)={}",
                    player.getGameProfile().getName(), scopeKey, ResearchRecipeIndex.gatedRecipeIds().size(), awarded, revoked);
        }
    }

    private static List<Recipe<?>> resolve(RecipeManager recipeManager, List<ResourceLocation> ids) {
        List<Recipe<?>> recipes = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            recipeManager.byKey(id).ifPresent(recipes::add);
        }
        return recipes;
    }

    private VanillaRecipeLockSync() {
    }
}
