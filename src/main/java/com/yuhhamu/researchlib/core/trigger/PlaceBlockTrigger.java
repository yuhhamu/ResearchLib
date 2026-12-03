package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * §70 (F-6, 2026-09-10) "特定のブロックを設置することで解除" トリガー。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:place_block", "block": "minecraft:crafting_table" }
 * }</pre>
 *
 * <p>検知は {@code BlockEvent.EntityPlaceEvent}（{@code ForgeEventFactory#onBlockPlace} から post、
 * 実在をmapped jarで確認済み、§70.2）。<b>WhoPutItThere の {@code PlacementRecordedEvent} は使わない</b>:
 * あちらは {@code #whoputitthere:tracked} ブロックタグに登録済みのブロックしか記録しないため、
 * 任意のブロックを対象にできるトリガーの土台としては、そのタグへの追記が別途必要になってしまう
 * （§66.4/§66.7）。設置者の追跡（誰が置いたかを後から引く）ではなく「今このプレイヤーが置いた」だけを
 * 見れば足りるので、素のForgeイベントの方が要件に合う。</p>
 *
 * <p>{@code MineBlockTrigger} と同様 {@code EventPriority.LOWEST} で購読し、キャンセルされた設置では
 * 発火しない。設置者が {@code Player} でない場合（ディスペンサー・他Modの機械等）は対象外。</p>
 */
public record PlaceBlockTrigger(Either<ResourceLocation, TagKey<Block>> block) implements ResearchTriggerCondition {

    public static final Codec<PlaceBlockTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockOrTagCodec.CODEC.fieldOf("block").forGetter(PlaceBlockTrigger::block)
    ).apply(instance, PlaceBlockTrigger::new));

    public static final TriggerConditionType<PlaceBlockTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "place_block"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        return context instanceof TriggerContext.BlockContext block
                && block.action() == TriggerContext.BlockAction.PLACE
                && BlockOrTagCodec.matches(this.block, block.state());
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.place_block";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
