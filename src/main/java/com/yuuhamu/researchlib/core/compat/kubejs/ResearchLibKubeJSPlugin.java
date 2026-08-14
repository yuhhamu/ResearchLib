package com.yuuhamu.researchlib.core.compat.kubejs;

import com.yuuhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * ResearchLibのKubeJSアドオン本体(design doc §12.9、2026-08-14導入)。
 *
 * <p><b>ロード条件について:</b> このクラスは{@code src/main/resources/kubejs.plugins.txt}に完全修飾
 * 名を書くことで登録される。これはKubeJS自身が持つプラグイン検出の仕組み(自身の{@code
 * kubejs.plugins.txt}走査＋{@code Class.forName}によるロード)であり、KubeJS本体のMod初期化コード
 * からしか呼ばれない。つまり <b>KubeJSが導入されていない環境では、このクラス(および
 * {@code core.compat.kubejs}パッケージ内の全クラス)はJVMに一切ロードされない</b>。これは
 * {@code client/jei/ResearchLibJeiPlugin}が{@code META-INF/services}経由のJEI自身のServiceLoaderで
 * しかロードされないのと全く同じ安全性の仕組みであり、ResearchLib本体のコード(このパッケージを除く)
 * はこのクラスを一切import・参照しない。</p>
 *
 * <p><b>{@code @Mod.EventBusSubscriber}を意図的に付けていない</b>点に注意: そのアノテーションは
 * KubeJSの有無に関わらずForge自身がMod jar全体を無条件に走査して見つけるものであり、上記の
 * 遅延ロード特性を台無しにしてしまう。代わりに{@link #init()}(KubeJSのプラグインライフサイクルが
 * 呼ぶ、design doc §12.9のフック一覧参照)の中で{@code MinecraftForge.EVENT_BUS.register(this)}を
 * 手動で呼び、Forgeイベントバスへの登録自体もKubeJS導入時にしか実行されないようにしている
 * (§12.7で確立した「CLIENT distの場合のみリスナー登録」と同じ防御パターンをKubeJS向けに適用)。</p>
 */
public class ResearchLibKubeJSPlugin extends KubeJSPlugin {

    @Override
    public void init() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void registerEvents() {
        ResearchLibKubeJSEvents.register();
    }

    @Override
    public void registerBindings(BindingsEvent event) {
        if (event.getType().isServer()) {
            event.add("ResearchLib", ResearchLibJS.INSTANCE);
        }
    }

    /** {@link ResearchNodeUnlockedEvent}を{@code ResearchLibEvents.nodeUnlocked}へ橋渡しする。 */
    @SubscribeEvent
    public void onNodeUnlocked(ResearchNodeUnlockedEvent event) {
        ResearchLibKubeJSEvents.NODE_UNLOCKED.post(ScriptType.SERVER, new NodeUnlockedEventJS(event));
    }
}
