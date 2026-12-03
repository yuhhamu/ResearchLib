package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * "アイテムをクラフトすることで解除" トリガー (design doc §6.10, ユーザー要望 2026-08-14)。
 * {@code PlayerEvent.ItemCraftedEvent} で検知する ({@code core.event.TriggerUnlockHandler})。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:craft_item", "item": "minecraft:iron_pickaxe" }
 * }</pre>
 *
 * {@code item} は完全一致のアイテムID、または {@code "#namespace:tag"} 形式のアイテムタグを受け付ける
 * （{@code ResearchConversion#input}、§6.2と同じ記法）。
 */
public record CraftItemTrigger(Either<ResourceLocation, TagKey<Item>> item) implements ResearchTriggerCondition {

    public static final Codec<CraftItemTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemOrTagCodec.CODEC.fieldOf("item").forGetter(CraftItemTrigger::item)
    ).apply(instance, CraftItemTrigger::new));

    public static final TriggerConditionType<CraftItemTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "craft_item"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        return context instanceof TriggerContext.ItemContext item
                && item.action() == TriggerContext.ItemAction.CRAFT
                && ItemOrTagCodec.matches(this.item, item.stack());
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.craft_item";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
