package com.yuuhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Built-in lock target {@code research_lib:recipe} (design doc §14.2/§14.6) - the generalization of
 * the now-removed {@code research_lib:unlock_recipe} {@code UnlockEffect}. Declares that this node
 * manages the crafting lock state of the listed recipes; whether a given recipe is actually
 * revealed by this node (vs. some other node) is governed by {@code ResearchNode#locks}/{@code
 * #reveals} (§14.2's partial-reveal semantics), not by anything in this record itself - this is
 * just the "which recipes" payload, consulted by {@link
 * com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex}.
 */
public record RecipeLockTarget(List<ResourceLocation> recipes) implements LockTarget {

    public static final Codec<RecipeLockTarget> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().fieldOf("recipes").forGetter(RecipeLockTarget::recipes)
    ).apply(instance, RecipeLockTarget::new));

    public static final LockTargetType<RecipeLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "recipe"), CODEC);

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
