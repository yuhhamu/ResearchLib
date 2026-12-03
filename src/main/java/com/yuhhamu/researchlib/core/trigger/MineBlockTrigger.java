package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.StrictOptionalFieldCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Map;
import java.util.Optional;

/**
 * §70 (F-6, 2026-09-10) "特定のブロックを採掘することで解除" トリガー。Factorio 2.0 の
 * 「エンティティを採掘する」トリガー技術 (FFF-376) の直接の翻案であり、F-6 で追加した5種のうち
 * <b>順序保証の中核</b>にあたる: 「原油を見たこともないのに石油精製を研究できる」という不自然さを
 * 解消する、というFactorio側の導入動機がそのまま「その鉱石に出会って初めてその研究が始められる」に
 * 対応する。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:mine_block", "block": "#minecraft:logs" }
 * "trigger": { "type": "research_lib:mine_block", "block": "minecraft:wheat", "state": { "age": "7" } }
 * }</pre>
 *
 * <p>検知は {@code BlockEvent.BreakEvent}（§14.4 の {@code crop_harvest} 行動ロックと同じイベント）。
 * ハンドラは {@code EventPriority.LOWEST} で購読するため、<b>同じ破壊が行動ロック等でキャンセルされた
 * 場合はトリガーも発火しない</b>（Forgeのイベントバスは既定で {@code receiveCanceled=false}）。
 * 「実際に採掘できた」ことだけを解禁条件にするための意図的な順序付け。</p>
 *
 * <p><b>§73.14 (2026-09-12) の {@code state}</b>: ブロックIDだけを見ていたため、「行動ロックが
 * キャンセルする行為と同じ行為」をトリガーに書き表せなかった。{@code crop_harvest} 行動ロックは
 * {@code CropBlock#isMaxAge} を見る＝<b>成熟した</b>作物の破壊しか止めないので、未成熟の小麦を壊すと
 * ロックはキャンセルせず、ブロックIDしか見ないトリガーの方だけが発火してしまう（実機検証で報告された
 * 「成長しきっていない小麦を破壊した場合、達成された」）。この任意フィールドは破壊されたブロックの
 * {@code BlockState} のプロパティを名前と値の文字列で突き合わせ、<b>すべて一致したときだけ</b>
 * マッチさせる。存在しないプロパティ名を書いた場合は決してマッチしない（黙って無視しない）。</p>
 */
public record MineBlockTrigger(Either<ResourceLocation, TagKey<Block>> block,
                               Optional<Map<String, String>> state) implements ResearchTriggerCondition {

    /**
     * §81 (2026-10-31): {@code state} を §52 の {@link StrictOptionalFieldCodec} に変更。DFU の
     * {@code optionalFieldOf} は present-but-malformed を欠落と同じ扱いにするので、{@code state}
     * が壊れていると<b>「state指定なし」に縮退</b>し、§73.14 で直したはずの
     * 「未成熟の小麦を壊してもトリガーが達成される」挙動がそのまま復活していた。
     */
    public static final Codec<MineBlockTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockOrTagCodec.CODEC.fieldOf("block").forGetter(MineBlockTrigger::block),
            StrictOptionalFieldCodec.of(Codec.unboundedMap(Codec.STRING, Codec.STRING), "state").forGetter(MineBlockTrigger::state)
    ).apply(instance, MineBlockTrigger::new));

    public static final TriggerConditionType<MineBlockTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "mine_block"), CODEC);

    /** Block-only shorthand, kept so existing call sites/tests need not pass {@code Optional.empty()}. */
    public MineBlockTrigger(Either<ResourceLocation, TagKey<Block>> block) {
        this(block, Optional.empty());
    }

    @Override
    public boolean matches(TriggerContext context) {
        if (!(context instanceof TriggerContext.BlockContext blockContext)) {
            return false;
        }
        if (blockContext.action() != TriggerContext.BlockAction.MINE) {
            return false;
        }
        if (!BlockOrTagCodec.matches(this.block, blockContext.state())) {
            return false;
        }
        return matchesState(blockContext.state());
    }

    private boolean matchesState(BlockState blockState) {
        Map<String, String> required = this.state.orElse(null);
        if (required == null || required.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : required.entrySet()) {
            Property<?> property = blockState.getBlock().getStateDefinition().getProperty(entry.getKey());
            if (property == null) {
                // A property this block does not have can never be satisfied - fail loudly by never
                // matching, rather than silently treating the condition as absent.
                return false;
            }
            if (!propertyValueEquals(blockState, property, entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static <T extends Comparable<T>> boolean propertyValueEquals(BlockState blockState, Property<T> property, String expected) {
        return property.getName(blockState.getValue(property)).equals(expected);
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.mine_block";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
