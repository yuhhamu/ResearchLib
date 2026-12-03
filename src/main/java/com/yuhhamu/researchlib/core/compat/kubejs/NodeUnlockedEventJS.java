package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.yuhhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import dev.latvian.mods.kubejs.event.EventJS;

/**
 * {@link ResearchNodeUnlockedEvent}(Java/Forge側の汎用アンロックイベント)をKubeJSスクリプトから
 * 見える形にラップしたもの(design doc §12.9)。研究ノードがどの{@code ResearchUnlockEffect}を持つ
 * かに関わらず、スコープに対してノードがアンロックされた瞬間に一度だけサーバー側で発火する。
 *
 * <p>KubeJSの慣習に合わせ、生の{@code ResourceLocation}/{@code UUID}ではなく文字列として公開する。</p>
 */
@Info("A research node was unlocked.")
public class NodeUnlockedEventJS extends EventJS {

    private final ResearchNodeUnlockedEvent event;

    public NodeUnlockedEventJS(ResearchNodeUnlockedEvent event) {
        this.event = event;
    }

    /** アンロックされた研究ノードのID。例: {@code "mymodpack:tier1/basic_smelting"} */
    @Info("Id of the unlocked node.")
    public String getNodeId() {
        return event.nodeId().toString();
    }

    /** アンロックしたスコープキー(チーム/サーバー全体/個人UUID、design doc §6.5)の文字列表現。 */
    @Info("The scope that unlocked it: a team, the whole server or a player UUID.")
    public String getScopeKey() {
        return event.scopeKey().toString();
    }
}
