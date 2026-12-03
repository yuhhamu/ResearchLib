package com.yuhhamu.researchlib.core.compat;

import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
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
 * {@link ResearchLockedRecipeSupport#isRecipeUnlocked} - the same gated-recipe/progress check the
 * vanilla-crafting-table path (§12.1) and the mod-owned-menu API already share - so "is this recipe
 * locked" logic lives in exactly one place regardless of which mod's block is asking.
 *
 * <p><b>§66 (2026-09-08)</b>: the placer lookup moved to WhoPutItThere (now a mandatory dependency).
 * ResearchLib's own {@code MachineScopeRegistry}/{@code MachineScopeStore}/
 * {@code MachinePlacementHandler}/{@code TrackedMachineBlocks} were deleted; this class is now the
 * only consumer of placer data and gets it through
 * {@link WhoPutItTherePlacerLookup#placerScopeOf(ServerLevel, BlockPos)}. Two consequences worth
 * knowing about:</p>
 * <ul>
 *   <li>What is stored is the <b>player</b> UUID, not a frozen scope key, so the scope is resolved
 *       <b>at check time</b> from the placer's current team/config state (rationale in
 *       {@code WhoPutItTherePlacerLookup}'s Javadoc).</li>
 *   <li>Which blocks are recorded is decided by the {@code #whoputitthere:tracked} block tag, not by
 *       a Java-side predicate registry. A compat module opts its blocks in by shipping a
 *       {@code data/whoputitthere/tags/blocks/tracked.json} entry.</li>
 * </ul>
 *
 * <p><b>Deliberately does not read any config toggle itself.</b> Each compat module owns its own
 * enable/disable config (e.g. {@code enable_vanilla_furnace_family_lock}) and is responsible for
 * checking it before calling here - see {@code core.compat.vanilla.VanillaStationCraftGate} for the
 * reference wrapper shape a future per-mod compat (Mekanism, etc., §12.8 planning) should follow:
 * check its own config, then delegate to this class.</p>
 *
 * <p><b>Fails closed when the placer is unknown (§67, 2026-09-08, user decision "設置者不明時は制限
 * するように変更してください")</b>, reversing the fail-open contract §66 inherited from the deleted
 * {@code MachineScopeRegistry}. A block with no WhoPutItThere record - one placed before the §66
 * migration, produced by a dispenser/piston, generated with the world (village furnaces), or simply
 * outside the {@code #whoputitthere:tracked} tag - now <b>gates every research-gated recipe</b>
 * instead of allowing them all. Fail-open left an easy bypass: any untracked furnace (a village one,
 * or one a dispenser placed) smelted locked recipes freely, which defeats the point of the lock.</p>
 *
 * <p><b>Ungated recipes are unaffected.</b> Every entry point starts with a {@link
 * ResearchRecipeIndex#isGated} test, so a furnace with no placer record still cooks food, smelts
 * ores and runs every other recipe no research node claims - exactly as {@link
 * ResearchLockedRecipeSupport#isRecipeUnlocked} treats untracked recipes for a known scope
 * (§12.2). Only recipes some node actually locks are withheld.</p>
 *
 * <p><b>§81 (2026-10-31) - 設置者不明時もサーバー全体スコープで進捗を見る.</b> §67 の fail-closed は
 * 「ゲート対象レシピなら無条件に拒否」という実装になっていたため、<b>解禁済みでも永久にロックされた
 * ままだった</b>。該当するのは村のかまど・ワールド生成のかまど・ディスペンサー設置・ピストンや
 * Create で動かされたかまど・{@code #whoputitthere:tracked} に入っていない他Modのかまど系など、
 * サバイバルで普通に遭遇するものばかりで、研究を解禁しても何も変わらないという致命的な挙動だった。
 * 設置者不明時は {@link DefaultScopeResolver#SERVER_WIDE_KEY} を使って
 * {@link ResearchLockedRecipeSupport#isRecipeUnlocked} を評価する。fail-closed の意図
 * (「他人のスコープで勝手にクラフトさせない」= 誰のものか分からない機械を無条件に通さない)は
 * 保たれたまま、解禁が反映されるようになる。{@code per_player_scope=false}(既定)では
 * サーバー全体スコープがまさに正しいスコープであり、per-player / FTB Teams 時は
 * {@code ActionLockEventHandler#onPortalSpawn} / {@code BrewingLockEventHandler} と同じ既知の
 * 近似(プレイヤーを特定できないイベントはサーバー全体スコープで判定)に揃えた形になる。</p>
 *
 * <p><b>§99 (2026-12-04, ユーザー方針「設置者がわからないものは基本的に疑わしきは罰する」).</b>
 * 設置者不明は {@link ResearchScopeResolver#scopeForUnknownActor()}: 進捗をサーバー全体で共有して
 * いるとき(既定)は誰が置いても同じなのでサーバー全体の進捗、個人・チーム進捗のときはゲート対象を
 * 常にロック(§67 の挙動)。</p>
 */
public final class MachineCraftGate {

    /** For tick-driven {@link BlockEntity}s tracked via placer scope (§12.5/§12.7/§66 pattern). */
    public static boolean isLocked(BlockEntity blockEntity, ResourceLocation recipeId) {
        // §81 (2026-10-31): ホットパスの早期リターン。AbstractFurnaceBlockEntity#serverTick は
        // 毎tick(点火中は2回)canBurn を呼ぶので、ここから先の BlockState取得 → config参照 →
        // WhoPutItThere SavedData参照 → スコープ解決 → 進捗参照までが毎tick走っていた。
        // ゲート対象レシピは全レシピのごく一部なので、この1回の Set ルックアップで大半が消える。
        if (!ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        Level level = blockEntity.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        Optional<UUID> scope = WhoPutItTherePlacerLookup.placerScopeOf(serverLevel, pos);
        // §99 (2026-12-04): 設置者不明は「誰か分からない」扱い。進捗共有(既定)ならサーバー全体、
        // 個人・チーム進捗ならゲート対象は常にロック(ユーザー方針「疑わしきは罰する」)。
        UUID scopeKey = scope.or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        return isLocked(scopeKey, serverLevel, recipeId);
    }

    /**
     * For compats that already have a resolved scope key directly (e.g. a per-player menu that
     * resolves scope from the interacting {@link net.minecraft.world.entity.player.Player} rather
     * than from block placer history - mirrors {@code core.recipe.VanillaMenuCraftGate}'s shape).
     */
    public static boolean isLocked(UUID scopeKey, ServerLevel serverLevel, ResourceLocation recipeId) {
        // §81: 同じ早期リターン(このオーバーロードを直接呼ぶコンパットも毎tick呼び出しがある)。
        if (!ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        ServerLevel overworld = serverLevel.getServer().overworld();
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId);
    }

    private MachineCraftGate() {
    }
}
