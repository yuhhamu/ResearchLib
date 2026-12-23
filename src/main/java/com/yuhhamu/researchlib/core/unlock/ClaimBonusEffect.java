package com.yuhhamu.researchlib.core.unlock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.StrictOptionalFieldCodec;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.UUID;

/**
 * Unlock effect {@code research_lib:claim_bonus}: extra claim / forceload capacity in Open Parties and
 * Claims, per research level. Nothing is applied or stored on unlock; OPAC's limit methods ask
 * {@link #totalFor} every time, so revoking the research or removing the mod undoes it.
 *
 * <pre>{@code {"type": "research_lib:claim_bonus", "claims": 10, "forceloads": 2}}</pre>
 */
public record ClaimBonusEffect(int claims, int forceloads) implements ResearchUnlockEffect {

    public static final Codec<ClaimBonusEffect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StrictOptionalFieldCodec.withDefault(Codec.INT, "claims", 0).forGetter(ClaimBonusEffect::claims),
            StrictOptionalFieldCodec.withDefault(Codec.INT, "forceloads", 0).forGetter(ClaimBonusEffect::forceloads)
    ).apply(instance, ClaimBonusEffect::new));

    public static final UnlockEffectType<ClaimBonusEffect> TYPE =
            ResearchUnlockEffects.register(new ResourceLocation(ResearchLib.MODID, "claim_bonus"), CODEC);

    /** The summed bonus of every unlocked node for {@code scopeKey}. */
    public static Totals totalFor(ServerLevel overworld, UUID scopeKey) {
        long claims = 0;
        long forceloads = 0;
        ScopeProgress progress = null;
        for (Map.Entry<ResourceLocation, ResearchNode> entry : ResearchDataManager.nodes().entrySet()) {
            for (ResearchUnlockEffect effect : entry.getValue().unlocks()) {
                if (effect instanceof ClaimBonusEffect bonus) {
                    if (progress == null) {
                        progress = ResearchProgressStore.get(overworld, scopeKey);
                    }
                    int level = ResearchLevelEffects.currentLevel(overworld, progress, entry.getKey(), entry.getValue());
                    claims += (long) bonus.claims() * level;
                    forceloads += (long) bonus.forceloads() * level;
                }
            }
        }
        return new Totals(claims, forceloads);
    }

    public record Totals(long claims, long forceloads) {
    }

    @Override
    public void apply(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
    }

    @Override
    public UnlockEffectType<?> type() {
        return TYPE;
    }
}
