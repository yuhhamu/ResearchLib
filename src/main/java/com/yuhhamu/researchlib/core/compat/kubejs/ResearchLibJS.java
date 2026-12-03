package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * {@code server_scripts}に{@code ResearchLib}というグローバル名で公開されるバインディング
 * (design doc §12.9)。{@link ResearchLibKubeJSPlugin#registerBindings}が登録する。
 *
 * <p>これはKubeJS連携方式(design doc §12選定時のユーザー選択「②KubeJS連携」)の中核: AE2/Mekanism
 * のような個別Mod対応を持たない、その他大勢のModのクラフト条件をModpack制作者が自前のKubeJSレシピ
 * イベント(例: {@code ItemEvents.craft}相当や各Modのカスタムレシピ条件)から直接判定できるようにする
 * 汎用的な足がかりであり、特定Modに依存しない。</p>
 *
 * <p>スクリプト側から緩い形式の文字列が渡されることを前提に、ID解析に失敗した場合は例外を投げず
 * 「未追跡として扱う」(アンロック済み扱い/通貨0)側に倒す。</p>
 */
@Info("ResearchLib queries for server scripts. Bad ids count as not tracked (unlocked / 0).")
public final class ResearchLibJS {

    public static final ResearchLibJS INSTANCE = new ResearchLibJS();

    /** {@code player}がそのレシピをアンロック済みか(そもそも研究対象外のレシピなら常にtrue)。 */
    @Info("Whether the player's scope has unlocked this recipe. Recipes no research locks are always unlocked.")
    public boolean isRecipeUnlocked(ServerPlayer player, String recipeId) {
        ResourceLocation id = ResourceLocation.tryParse(recipeId);
        if (id == null) {
            return true;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return ResearchLockedRecipeSupport.isRecipeUnlocked(player.serverLevel().getServer().overworld(), scopeKey, id);
    }

    /** 明示的なスコープキー(design doc §6.5)を指定してレシピのアンロック状態を調べる版。 */
    @Info("isRecipeUnlocked for an explicit scope key.")
    public boolean isRecipeUnlockedForScope(ServerPlayer contextPlayer, String scopeKeyString, String recipeId) {
        ResourceLocation id = ResourceLocation.tryParse(recipeId);
        UUID scopeKey = parseUuid(scopeKeyString);
        if (id == null || scopeKey == null) {
            return true;
        }
        return ResearchLockedRecipeSupport.isRecipeUnlocked(contextPlayer.serverLevel().getServer().overworld(), scopeKey, id);
    }

    /** {@code player}のスコープが研究ノード自体をアンロック済みか(通貨経由/トリガー経由問わず)。 */
    @Info("Whether the player's scope has unlocked this node.")
    public boolean isNodeUnlocked(ServerPlayer player, String nodeId) {
        ResourceLocation id = ResourceLocation.tryParse(nodeId);
        if (id == null) {
            return false;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return ResearchProgressStore.isUnlocked(player.serverLevel().getServer().overworld(), scopeKey, id);
    }

    /**
     * {@code player}のスコープが{@code nodeId}自身に投入済みの{@code currencyId}進捗(未追跡なら0)。
     * <b>2026-08-14再改訂</b>: 旧{@code getCurrency(player, currencyId)}(スコープ共有プールの残高を
     * 返す想定だったAPI)を撤廃し、ノード単位で問い合わせる形に置き換えた(design doc §6.3・§6.9 -
     * Factorio同様、進捗は技術＝ノードごとに個別保持され、他のノードには一切流用されない)。
     */
    @Info("Progress of this currency put into this node by the player's scope (0 if none).")
    public long getNodeProgress(ServerPlayer player, String nodeId, String currencyId) {
        ResourceLocation nId = ResourceLocation.tryParse(nodeId);
        ResourceLocation cId = ResourceLocation.tryParse(currencyId);
        if (nId == null || cId == null) {
            return 0L;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(player.serverLevel().getServer().overworld(), scopeKey);
        return progress.getNodeCurrency(nId, cId);
    }

    /**
     * {@code player}が現在選択中の研究ノードにおける{@code currencyId}進捗(未選択なら0)。
     * Factorioの「現在アクティブな研究の進捗」に相当する簡易版({@link #getNodeProgress}の糖衣)。
     */
    @Info("Progress of this currency in the player's current research (0 if none).")
    public long getCurrentResearchProgress(ServerPlayer player, String currencyId) {
        ResourceLocation cId = ResourceLocation.tryParse(currencyId);
        if (cId == null) {
            return 0L;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(player.serverLevel().getServer().overworld(), scopeKey);
        return progress.activeNode().map(nodeId -> progress.getNodeCurrency(nodeId, cId)).orElse(0L);
    }

    /**
     * {@code player}のスコープで{@code actionId}(design doc §14.4/§14.8のTier2)がロックされているか。
     * どの研究ノードの{@code locks}にも一切宣言されていないaction idは常に{@code false}(未追跡=常に許可、
     * §12.1の他のLockTargetと同じopt-in原則)。ID解析に失敗した場合も同じく{@code false}に倒す
     * (このメソッドの利用文脈では「ロックされていない」が安全側のデフォルト)。実際にどのForgeイベントを
     * キャンセルするかはModpack制作者自身のKubeJSスクリプト側の責務(§14.8のハイブリッド方式Tier2)。
     */
    @Info("Whether this action is locked for the player's scope. Actions no research locks are never locked.")
    public boolean isActionLocked(ServerPlayer player, String actionId) {
        ResourceLocation id = ResourceLocation.tryParse(actionId);
        if (id == null) {
            return false;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return ActionLockSupport.isActionLocked(player.serverLevel().getServer().overworld(), scopeKey, id);
    }

    /** {@code player}の解決済みスコープキー(design doc §6.5)を文字列で返す。スクリプト側で独自データをキー付けする用途向け。 */
    @Info("The player's scope key, e.g. to key your own data.")
    public String getScopeKey(ServerPlayer player) {
        return ResearchScopeResolver.get().resolveScopeKey(player).toString();
    }

    private static UUID parseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private ResearchLibJS() {
    }
}
