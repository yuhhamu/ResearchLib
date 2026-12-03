package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/**
 * §70 (F-6, 2026-09-10) "特定の敵/エンティティを撃破することで解除" トリガー。Factorio に直接の
 * 対応物は無いが、Minecraft で「その脅威に実際に出会った」ことを示す最も自然な行為であり、
 * F-6 の狙い（順序の保証）を戦闘系のツリー分岐に持ち込むための観点として追加した。
 *
 * <pre>{@code
 * "trigger": { "type": "research_lib:kill_entity", "entity": "#minecraft:skeletons" }
 * }</pre>
 *
 * <p>検知は {@code LivingDeathEvent}。{@code DamageSource#getEntity()} が {@code Player} の場合のみ
 * 対象とする（間接攻撃も含む: 矢の場合 {@code getEntity()} は射手、{@code getDirectEntity()} が矢）。
 * ペットや他Mobによるキルはプレイヤーのスコープにひもづけられないためスコープ外。</p>
 */
public record KillEntityTrigger(Either<ResourceLocation, TagKey<EntityType<?>>> entity) implements ResearchTriggerCondition {

    public static final Codec<KillEntityTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            EntityTypeOrTagCodec.CODEC.fieldOf("entity").forGetter(KillEntityTrigger::entity)
    ).apply(instance, KillEntityTrigger::new));

    public static final TriggerConditionType<KillEntityTrigger> TYPE =
            ResearchTriggerConditions.register(new ResourceLocation(ResearchLib.MODID, "kill_entity"), CODEC);

    @Override
    public boolean matches(TriggerContext context) {
        return context instanceof TriggerContext.EntityKillContext kill
                && EntityTypeOrTagCodec.matches(this.entity, kill.type());
    }

    @Override
    public String hintTranslationKey() {
        return "research_lib.tooltip.trigger_unlock.kill_entity";
    }

    @Override
    public TriggerConditionType<?> type() {
        return TYPE;
    }
}
