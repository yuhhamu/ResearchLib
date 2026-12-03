package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.RecipeLockGroup;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * Built-in lock target {@code research_lib:recipe} (design doc §14.2/§14.6) - the generalization of
 * the now-removed {@code research_lib:unlock_recipe} {@code UnlockEffect}. Declares that this node
 * manages the crafting lock state of the listed recipes; whether a given recipe is actually
 * revealed by this node (vs. some other node) is governed by {@code ResearchNode#locks}/{@code
 * #reveals} (§14.2's partial-reveal semantics), not by anything in this record itself - this is
 * just the "which recipes" payload, consulted by {@link
 * com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex}.
 *
 * <p><b>§24.2.2 (2026-08-16, `recipe_lock_group`):</b> a node may declare the recipe set either
 * directly via {@code recipes} (a plain list of recipe ids, the original form) or indirectly via
 * {@code group} (a single {@code recipe_lock_group} id, see {@link RecipeLockGroup}) - exactly one
 * of the two must be present in the JSON. {@code group} is resolved to its full recipe id list
 * right here, at {@code research_node} Codec decode time (not deferred to graph construction or
 * index rebuild): {@link #recipes()} on any decoded instance is therefore always already the flat,
 * fully-expanded list regardless of which JSON form was used, so every downstream consumer
 * ({@link com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex}, JEI, {@code
 * VanillaRecipeLockSync}, {@code ResearchNode#validate}'s reveals-subset-of-locks check, ...) needs
 * zero changes to support groups.</p>
 *
 * <p>This relies on {@code ResearchDataManager}'s reload listener registration order
 * ({@code RECIPE_LOCK_GROUPS} registered before {@code NODES}) - {@code PreparableReloadListener}s
 * apply strictly in registration order (a listener's apply stage only begins once every
 * previously-registered listener's apply stage has fully completed - the same guarantee vanilla
 * itself relies on, e.g. tags finishing their apply stage before recipes/advancements begin
 * theirs), so {@link ResearchDataManager#recipeLockGroups()} is guaranteed fully populated by the
 * time this Codec runs.</p>
 */
public record RecipeLockTarget(List<ResourceLocation> recipes, Optional<ResourceLocation> group) implements LockTarget {

    /** Back-compat shorthand: an inline {@code recipes} list with no {@code group} provenance. */
    public RecipeLockTarget(List<ResourceLocation> recipes) {
        this(recipes, Optional.empty());
    }

    /**
     * §81 (2026-10-31): {@code group} is <b>provenance only</b> and is deliberately excluded from
     * equality. Two targets gating the same recipe set are the same gate whether the JSON wrote it
     * inline or via a {@code recipe_lock_group}, and several things rely on exactly that:
     * {@code ResearchNode#validate}'s "{@code reveals} ⊆ {@code locks}" check (a node may well
     * declare the group in {@code locks} and the expanded list in {@code reveals}), and every
     * {@code List#contains}/{@code Set} use of a lock target elsewhere. Keeping the extra component
     * out of {@code equals}/{@code hashCode} makes adding it a pure round-trip fix with no
     * behavioural change.
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof RecipeLockTarget target && recipes.equals(target.recipes);
    }

    @Override
    public int hashCode() {
        return recipes.hashCode();
    }

    /** Raw on-disk shape before group expansion (§24.2.2) - never exposed outside this class. */
    private record Raw(Optional<List<ResourceLocation>> recipes, Optional<ResourceLocation> group) {
        static final MapCodec<Raw> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("recipes").forGetter(Raw::recipes),
                ResourceLocation.CODEC.optionalFieldOf("group").forGetter(Raw::group)
        ).apply(instance, Raw::new));
    }

    /**
     * <b>§52 (2026-09-08) fix - this MUST stay a {@link MapCodec}-backed codec.</b> {@link
     * LockTargets#CODEC} is a DFU {@code KeyDispatchCodec} ({@code Codec#dispatch("type", ...)}),
     * which only decodes the per-type fields <em>inline</em> (i.e. {@code {"type": ..., "recipes":
     * [...]}} - the shape every research_node JSON in this repo uses) when the per-type codec is a
     * {@code MapCodec.MapCodecCodec}. Any other {@code Codec} (the previous §24.2.2 implementation
     * used {@code Raw.CODEC.comapFlatMap(...)}, which returns a plain {@code Codec}) makes the
     * dispatcher look for a nested {@code "value"} object instead, so the inline form fails to decode
     * with {@code "Not a JSON object: null"}. That failure was then silently swallowed by
     * {@code ResearchNode}'s {@code optionalFieldOf("locks", List.of())} (DFU's
     * {@code OptionalFieldCodec} returns the default on any decode error), so every node declaring a
     * {@code research_lib:recipe} lock (93 nodes) loaded with an <em>empty</em> {@code locks} list -
     * no recipe was ever gated, and the baseline {@code VanillaRecipeLockSync} awarded every crafting
     * recipe to every player on login. Verified empirically against DFU 6.0.8 (the exact version
     * Minecraft 1.20.1 ships) - see design doc §52 for the reproduction.
     *
     * <p>{@code MapCodec#flatXmap} keeps the {@code MapCodec} identity, so {@code .codec()} yields
     * the {@code MapCodecCodec} the dispatcher needs; group expansion still happens at decode time
     * exactly as before.</p>
     */
    public static final Codec<RecipeLockTarget> CODEC = Raw.MAP_CODEC.flatXmap(
            RecipeLockTarget::fromRaw,
            RecipeLockTarget::toRaw
    ).codec();

    /**
     * §81 (2026-10-31): encode writes the original {@code group} reference back when the node was
     * written that way, instead of always emitting the expanded {@code recipes} list.
     *
     * <p>The old encoder unconditionally wrote {@code recipes}, so a node authored as
     * {@code {"type":"research_lib:recipe","group":"research_lib:dyed_wool"}} came back out of the
     * in-game node editor ({@code /research editor} → {@code SaveEditorDataPacket}) as a frozen
     * literal list. From then on the group reference was gone: editing the
     * {@code recipe_lock_group} JSON - the entire point of §24.2.2 - no longer affected that
     * node.</p>
     */
    private static DataResult<Raw> toRaw(RecipeLockTarget target) {
        if (target.group().isPresent()) {
            return DataResult.success(new Raw(Optional.empty(), target.group()));
        }
        return DataResult.success(new Raw(Optional.of(target.recipes()), Optional.empty()));
    }

    public static final LockTargetType<RecipeLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "recipe"), CODEC);

    private static DataResult<RecipeLockTarget> fromRaw(Raw raw) {
        boolean hasRecipes = raw.recipes().isPresent();
        boolean hasGroup = raw.group().isPresent();
        if (hasRecipes == hasGroup) {
            return DataResult.error(() -> "research_lib:recipe lock target requires exactly one of 'recipes' or 'group' (design doc §24.2.2)");
        }
        if (hasRecipes) {
            if (raw.recipes().get().isEmpty()) {
                return DataResult.error(() -> "research_lib:recipe lock target declares an empty 'recipes' list - it would gate nothing (design doc §52 defensive check)");
            }
            return DataResult.success(new RecipeLockTarget(raw.recipes().get(), Optional.empty()));
        }
        ResourceLocation groupId = raw.group().get();
        RecipeLockGroup group = ResearchDataManager.recipeLockGroups().get(groupId);
        if (group == null) {
            return DataResult.error(() -> "research_lib:recipe lock target references unknown recipe_lock_group: " + groupId);
        }
        if (group.values().isEmpty()) {
            return DataResult.error(() -> "research_lib:recipe lock target references recipe_lock_group " + groupId + " which resolves to zero recipes - it would gate nothing (design doc §52 defensive check)");
        }
        // §81: 元の group 参照を保持して encode 時に書き戻す(toRaw 参照)。
        return DataResult.success(new RecipeLockTarget(group.values(), Optional.of(groupId)));
    }

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
