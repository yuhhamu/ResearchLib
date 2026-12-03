package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * §70 (F-6, 2026-09-10) "アイテムを製錬/調理して取り出すことで解除" トリガー。Factorio 2.0 の
 * 「アイテム/流体をクラフトする」トリガー技術 (FFF-376) の翻案のうち、Minecraft では
 * <b>クラフトとは別経路</b>である「かまど系での加工」を独立した観点として扱うためのもの。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:smelt_item", "item": "minecraft:iron_ingot" }
 * }</pre>
 *
 * <p>検知は {@code PlayerEvent.ItemSmeltedEvent}（{@code ForgeEventFactory#firePlayerSmeltedEvent}
 * から post、実在をmapped jarで確認済み、§70.2）。これは <b>かまど/溶鉱炉/燻製器の結果スロットから
 * プレイヤーが取り出した瞬間</b>に発火する共通イベントであり、ホッパーによる自動搬出は対象外という、
 * {@code PickupItemTrigger} と同種の意図的に狭い定義になる（「加工品を実際に手にした」という
 * 順序保証が目的なので、自動化された搬出まで拾う必要がない）。</p>
 */
public record SmeltItemTrigger(Either<ResourceLocation, TagKey<Item>> item) implements ResearchTriggerCondition {

    public static final Codec<SmeltItemTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemOrTagCodec.CODEC.fieldOf("item").forGetter(SmeltItemTrigger::item)
    ).apply(instance, SmeltItemTrigger::new));

    public static final TriggerConditionType<SmeltItemTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "smelt_item"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        return context instanceof TriggerContext.ItemContext item
                && item.action() == TriggerContext.ItemAction.SMELT
                && ItemOrTagCodec.matches(this.item, item.stack());
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.smelt_item";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
