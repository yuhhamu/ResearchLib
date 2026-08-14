package com.yuuhamu.researchlib.core.unlock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

/** Built-in unlock effect {@code research_lib:unlock_recipe} (design doc §6.2). */
public record UnlockRecipeEffect(List<ResourceLocation> recipes) implements ResearchUnlockEffect {

    public static final Codec<UnlockRecipeEffect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().fieldOf("recipes").forGetter(UnlockRecipeEffect::recipes)
    ).apply(instance, UnlockRecipeEffect::new));

    public static final UnlockEffectType<UnlockRecipeEffect> TYPE =
            ResearchUnlockEffects.register(new ResourceLocation(ResearchLib.MODID, "unlock_recipe"), CODEC);

    @Override
    public void apply(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
        ResourceLocation[] recipeIds = recipes.toArray(new ResourceLocation[0]);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                player.awardRecipesByKey(recipeIds);
            }
        }
    }

    @Override
    public UnlockEffectType<?> type() {
        return TYPE;
    }
}
