package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.Extra;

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

    /**
     * {@code server_scripts}: {@code ResearchLibEvents.nodeSelected(event => { ... })} (§15.5,
     * 2026-08-15新設)
     */
    public static final EventHandler NODE_SELECTED = GROUP.server("nodeSelected", () -> NodeSelectedEventJS.class);

    /**
     * {@code server_scripts}: {@code ResearchLibEvents.queueChanged(event => { ... })} (§15.5,
     * 2026-08-15新設)
     */
    public static final EventHandler QUEUE_CHANGED = GROUP.server("queueChanged", () -> QueueChangedEventJS.class);

    /**
     * {@code server_scripts}: {@code ResearchLibEvents.treeSelectionFinalized(event => { ... })}
     * (§15.5, 2026-08-15新設)
     */
    public static final EventHandler TREE_SELECTION_FINALIZED =
            GROUP.server("treeSelectionFinalized", () -> TreeSelectionFinalizedEventJS.class);

    /**
     * {@code server_scripts}: {@code ResearchLibEvents.fireEvent('name', event => { ... })} (§95,
     * 2026-12-03新設)。{@code research_lib:fire_event} の解禁効果を受け取る。名前を省くと全件。
     */
    public static final EventHandler FIRE_EVENT = GROUP.server("fireEvent", () -> FireEventEventJS.class).extra(Extra.STRING);

    /**
     * {@code server_scripts}: {@code ResearchLibEvents.define(event => { ... })} (§96, 2026-12-03新設)。
     * 研究ツリーとノードをスクリプトだけで定義する。データの再読み込みのたびに呼ばれる。
     */
    public static final EventHandler DEFINE = GROUP.server("define", () -> DefineEventJS.class);

    public static final EventHandler MODIFY_GUI = GROUP.startup("modifyGui", () -> GuiLayoutBuilderJS.class).extra(Extra.REQUIRES_ID);

    public static final EventHandler DRAW_GUI = GROUP.client("drawGui", () -> MachineGuiEventJS.class).extra(Extra.ID);

    public static final EventHandler GUI_TOOLTIP = GROUP.client("guiTooltip", () -> MachineGuiEventJS.class).extra(Extra.ID);

    /** {@link ResearchLibKubeJSPlugin#registerEvents()}から一度だけ呼ばれる。 */
    public static void register() {
        GROUP.register();
    }

    private ResearchLibKubeJSEvents() {
    }
}
