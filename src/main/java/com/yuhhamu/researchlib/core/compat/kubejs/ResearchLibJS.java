package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.typings.Param;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchWork;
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
 * 「未追跡として扱う」(アンロック済み扱い/進捗0)側に倒す。</p>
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
     * {@code player}のスコープが{@code nodeId}の今のレベルで終えたサイクル数(研究していなければ0)。
     * §102 (2026-12-07): 以前は旧方式の通貨コストの進捗を通貨IDで問い合わせる形で、サイエンスパック式の
     * ノードでは常に0だった。通貨コストの廃止に合わせて通貨IDの引数を外した。
     */
    @Info(value = "Science-pack cycles the player's scope has completed on this node's current level (0 if none).",
            params = {@Param(name = "player", value = "The player"), @Param(name = "nodeId", value = "Research node id")})
    public long getNodeProgress(ServerPlayer player, String nodeId) {
        ResourceLocation nId = ResourceLocation.tryParse(nodeId);
        if (nId == null) {
            return 0L;
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(player.serverLevel().getServer().overworld(), scopeKey);
        return cyclesOf(progress, nId);
    }

    /** {@code player}が現在研究中のノードで終えたサイクル数(研究中でなければ0)。 */
    @Info(value = "Science-pack cycles completed on the player's current research (0 if nothing is being researched).",
            params = {@Param(name = "player", value = "The player")})
    public long getCurrentResearchProgress(ServerPlayer player) {
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(player.serverLevel().getServer().overworld(), scopeKey);
        return progress.activeNode().map(nodeId -> cyclesOf(progress, nodeId)).orElse(0L);
    }

    private static long cyclesOf(ScopeProgress progress, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null || node.scienceCost().isEmpty()) {
            return 0L;
        }
        int level = progress.getCompletedLevels(nodeId) + 1;
        return ResearchWork.cycles(progress.getScienceWork(nodeId), node.effectiveProcessingTicks(level));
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
