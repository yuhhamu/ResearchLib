package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * "アイテムを拾う(地面から)ことで解除" トリガー (design doc §6.10, ユーザー要望 2026-08-14)。
 * {@code PlayerEvent.ItemPickupEvent} で検知する ({@code core.event.TriggerUnlockHandler})。地面の
 * アイテムエンティティを拾った瞬間のみを対象とする、意図的に狭い定義（クラフト結果の受け取りやチェスト
 * からの取り出し等、経路を問わない広い「入手」ではない、2026-08-14ユーザー確認）。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:pickup_item", "item": "minecraft:diamond" }
 * }</pre>
 */
public record PickupItemTrigger(Either<ResourceLocation, TagKey<Item>> item) implements ResearchTriggerCondition {

    public static final Codec<PickupItemTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemOrTagCodec.CODEC.fieldOf("item").forGetter(PickupItemTrigger::item)
    ).apply(instance, PickupItemTrigger::new));

    public static final TriggerConditionType<PickupItemTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "pickup_item"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        return context instanceof TriggerContext.ItemContext item
                && item.action() == TriggerContext.ItemAction.PICKUP
                && ItemOrTagCodec.matches(this.item, item.stack());
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.pickup_item";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
