package com.yuuhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;

/**
 * ResearchLib専用のKubeJSイベントグループ(design doc §12.9)。{@code server_scripts}から
 * {@code ResearchLibEvents.nodeUnlocked(event => { ... })} の形で購読できる。
 *
 * <p>このクラス自体は{@link ResearchLibKubeJSPlugin#registerEvents()}からのみ触れられ、そのプラグ
 * インクラス自体がKubeJS自身の{@code kubejs.plugins.txt}駆動のプラグイン検出でしかロードされない
 * (KubeJS未導入時はJVMに一切ロードされない)ため、{@code core.compat.kubejs}パッケージ全体でKubeJS
 * のAPI型を無条件にimportして問題ない。詳細は{@link ResearchLibKubeJSPlugin}のJavadoc参照。</p>
 */
public final class ResearchLibKubeJSEvents {

    public static final EventGroup GROUP = EventGroup.of("ResearchLibEvents");

    /** {@code server_scripts}: {@code ResearchLibEvents.nodeUnlocked(event => { ... })} */
    public static final EventHandler NODE_UNLOCKED = GROUP.server("nodeUnlocked", () -> NodeUnlockedEventJS.class);

    /** {@link ResearchLibKubeJSPlugin#registerEvents()}から一度だけ呼ばれる。 */
    public static void register() {
        GROUP.register();
    }

    private ResearchLibKubeJSEvents() {
    }
}
