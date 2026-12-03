package com.yuhhamu.researchlib.core.trigger;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * §70 (F-6, 2026-09-10) "特定の次元に入ることで解除" トリガー。§14.4 の
 * {@code research_lib:nether_portal_creation} 行動ロック（ネザーゲートを作らせない側）と対になる
 * 解禁側で、「実際にネザー/エンドへ到達した」ことを前提に後段の研究を並べられるようにする。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:enter_dimension", "dimension": "minecraft:the_nether" }
 * }</pre>
 *
 * <p>検知は {@code PlayerEvent.PlayerChangedDimensionEvent}（{@code getTo()} が
 * {@code ResourceKey<Level>}、実在をmapped jarで確認済み、§70.2）。<b>次元はタグ指定に対応しない</b>:
 * バニラ/Forgeに次元のタグレジストリは無く（{@code Registries.DIMENSION} は動的レジストリのキーで、
 * データパックからタグを張る一般的な手段がない）、単一IDのみを受け付ける。他の4種との一貫性が崩れる
 * 唯一の箇所なので明示しておく。</p>
 *
 * <p>「次元の変更」イベントであるため、<b>すでにその次元に居るプレイヤーには発火しない</b>（前提条件が
 * 後から満たされた場合は、いったん別次元へ移動して入り直す必要がある）。</p>
 */
public record EnterDimensionTrigger(ResourceLocation dimension) implements ResearchTriggerCondition {

    public static final Codec<EnterDimensionTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("dimension").forGetter(EnterDimensionTrigger::dimension)
    ).apply(instance, EnterDimensionTrigger::new));

    public static final TriggerConditionType<EnterDimensionTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "enter_dimension"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        if (!(context instanceof TriggerContext.DimensionContext entered)) {
            return false;
        }
        ResourceKey<Level> key = entered.dimension();
        return key != null && key.location().equals(dimension);
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.enter_dimension";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
