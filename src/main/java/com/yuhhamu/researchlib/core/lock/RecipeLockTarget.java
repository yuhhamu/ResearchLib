package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.RecipeLockGroup;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.spec.RecipeFilter;
import com.yuhhamu.researchlib.core.spec.SpecResolver;
import com.google.gson.JsonElement;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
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
 *
 * <p><b>§96 (2026-12-03):</b> a third form, {@code filter}, holds a KubeJS-style
 * {@link RecipeFilter} ({@code {"output": "minecraft:stone"}}, {@code {"mod": "create"}}, ...).
 * It is resolved against the server's recipe manager when the lock indices are rebuilt
 * ({@link SpecResolver}), so {@link #recipes()} is a method rather than a record component.</p>
 */
public record RecipeLockTarget(List<ResourceLocation> ids, Optional<ResourceLocation> group, Optional<RecipeFilter> filter)
        implements LockTarget {

    /** Back-compat shorthand: an inline {@code recipes} list with no {@code group} provenance. */
    public RecipeLockTarget(List<ResourceLocation> recipes) {
        this(recipes, Optional.empty(), Optional.empty());
    }

    /** The recipes this target gates: the listed / group ids, or the filter's current matches (§96). */
    public List<ResourceLocation> recipes() {
        return filter.map(SpecResolver::recipes).orElse(ids);
    }

    /**
     * §81: {@code group} is provenance only and excluded from equality (a group and its expanded list
     * are the same gate - {@code ResearchNode#validate}'s reveals-subset-of-locks check relies on it).
     * §96: a filter compares by its source JSON.
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof RecipeLockTarget target && ids.equals(target.ids) && filter.equals(target.filter);
    }

    @Override
    public int hashCode() {
        return 31 * ids.hashCode() + filter.hashCode();
    }

    private static final Codec<JsonElement> JSON_CODEC = Codec.PASSTHROUGH.xmap(
            dynamic -> dynamic.convert(JsonOps.INSTANCE).getValue(),
            json -> new Dynamic<>(JsonOps.INSTANCE, json)
    );

    /** Raw on-disk shape before group expansion (§24.2.2) - never exposed outside this class. */
    private record Raw(Optional<List<ResourceLocation>> recipes, Optional<ResourceLocation> group, Optional<JsonElement> filter) {
        static final MapCodec<Raw> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("recipes").forGetter(Raw::recipes),
                ResourceLocation.CODEC.optionalFieldOf("group").forGetter(Raw::group),
                JSON_CODEC.optionalFieldOf("filter").forGetter(Raw::filter)
        ).apply(instance, Raw::new));
    }

    /**
     * §52: this MUST stay a {@link MapCodec}-backed codec - {@link LockTargets#CODEC} dispatches on
     * {@code "type"} and only decodes the per-type fields inline when the per-type codec is a
     * {@code MapCodecCodec} (design doc §52).
     */
    public static final Codec<RecipeLockTarget> CODEC = Raw.MAP_CODEC.flatXmap(
            RecipeLockTarget::fromRaw,
            RecipeLockTarget::toRaw
    ).codec();

    /** §81: writes the original {@code group} / §96 {@code filter} back instead of the expanded list. */
    private static DataResult<Raw> toRaw(RecipeLockTarget target) {
        if (target.filter().isPresent()) {
            return DataResult.success(new Raw(Optional.empty(), Optional.empty(), Optional.of(target.filter().get().source())));
        }
        if (target.group().isPresent()) {
            return DataResult.success(new Raw(Optional.empty(), target.group(), Optional.empty()));
        }
        return DataResult.success(new Raw(Optional.of(target.ids()), Optional.empty(), Optional.empty()));
    }

    public static final LockTargetType<RecipeLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "recipe"), CODEC);

    private static DataResult<RecipeLockTarget> fromRaw(Raw raw) {
        int forms = (raw.recipes().isPresent() ? 1 : 0) + (raw.group().isPresent() ? 1 : 0) + (raw.filter().isPresent() ? 1 : 0);
        if (forms != 1) {
            return DataResult.error(() -> "research_lib:recipe lock target requires exactly one of 'recipes', 'group' or 'filter' (design doc §24.2.2/§96)");
        }
        if (raw.filter().isPresent()) {
            return RecipeFilter.parse(raw.filter().get())
                    .map(f -> new RecipeLockTarget(List.of(), Optional.empty(), Optional.of(f)));
        }
        if (raw.recipes().isPresent()) {
            if (raw.recipes().get().isEmpty()) {
                return DataResult.error(() -> "research_lib:recipe lock target declares an empty 'recipes' list - it would gate nothing (design doc §52 defensive check)");
            }
            return DataResult.success(new RecipeLockTarget(raw.recipes().get()));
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
        return DataResult.success(new RecipeLockTarget(group.values(), Optional.of(groupId), Optional.empty()));
    }

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
