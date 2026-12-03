package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * §89 (2026-12-03, ユーザー要望「特定機械のロックとは、"かまど"での加工やModで言うとMekanismの"粉砕機"
 * での加工などの物です」): built-in lock target {@code research_lib:recipe_type} - "processing in a
 * machine". Gates <em>every</em> recipe of the listed {@code RecipeType}s
 * ({@code minecraft:smelting} = furnace, {@code minecraft:blasting} = blast furnace,
 * {@code mekanism:crushing} = Crusher and its factories, ...).
 *
 * <pre>{"type": "research_lib:recipe_type", "recipe_types": ["minecraft:smelting"]}</pre>
 *
 * <p>The recipe types are expanded to concrete recipe ids by {@code ResearchRecipeIndex#rebuild}
 * (it has the server's {@code RecipeManager}; this codec runs before recipes are known), after
 * which every existing recipe gate - the vanilla furnace/campfire/stonecutter/smithing mixins, the
 * crafting-table recipe book, AE2 jobs, JEI, the KubeJS {@code isRecipeLocked} binding - treats them
 * exactly like recipes listed one by one in a {@code research_lib:recipe} lock. A machine whose mod
 * ResearchLib has no gate for (Mekanism today, design doc §12.8 Phase 4) is shown as locked in JEI
 * but not actually stopped.</p>
 */
public record RecipeTypeLockTarget(List<ResourceLocation> recipeTypes) implements LockTarget {

    /** MapCodec + {@code MapCodec#flatXmap(...).codec()}: the per-type codec must stay a MapCodecCodec
     * for {@link LockTargets#CODEC}'s dispatch to read the inline form (see ElementLockTarget, §52). */
    private static final MapCodec<RecipeTypeLockTarget> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceLocation.CODEC.listOf().fieldOf("recipe_types").forGetter(RecipeTypeLockTarget::recipeTypes)
    ).apply(instance, RecipeTypeLockTarget::new));

    public static final Codec<RecipeTypeLockTarget> CODEC = MAP_CODEC.flatXmap(
            target -> target.recipeTypes().isEmpty()
                    ? DataResult.<RecipeTypeLockTarget>error(() -> "research_lib:recipe_type lock target lists no recipe_types - it would gate nothing")
                    : DataResult.success(target),
            DataResult::success).codec();

    public static final LockTargetType<RecipeTypeLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "recipe_type"), CODEC);

    public RecipeTypeLockTarget {
        recipeTypes = List.copyOf(recipeTypes);
    }

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
