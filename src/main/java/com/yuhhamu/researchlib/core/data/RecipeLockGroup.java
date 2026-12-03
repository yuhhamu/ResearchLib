package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * data/&lt;namespace&gt;/recipe_lock_group/&lt;id&gt;.json (design doc §24.2.2): a vanilla-tag-JSON
 * style bundle of recipe ids ({@code {"replace": false, "values": [...]}}), used exclusively as an
 * alternative "group" payload for {@code research_lib:recipe} lock targets ({@code
 * com.yuhhamu.researchlib.core.lock.RecipeLockTarget}) - see that class's Javadoc for how {@code
 * group} references get expanded into a plain {@code recipes} list at {@code research_node} decode
 * time.
 *
 * <p>{@code replace} is accepted for schema parity with vanilla's tag file format (so a future
 * cross-datapack merge implementation is a pure internal change, no JSON schema break) but is
 * currently a no-op: like every other {@code research_lib} data-driven type ({@code research_node},
 * {@code research_currency}, etc.), this reload listener resolves one JSON file per id (the
 * highest-priority datapack's file wins outright) rather than incrementally merging {@code values}
 * across multiple datapacks the way vanilla's dedicated {@code TagLoader} does. A datapack wanting
 * to extend a group must currently republish the id with the full desired {@code values} list -
 * documented as a known scope limitation (2026-08-16) rather than guessed at further, since
 * building/verifying a bespoke multi-pack merge reader was assessed as unjustified risk/scope for
 * this pass.</p>
 */
public record RecipeLockGroup(boolean replace, List<ResourceLocation> values) {

    public static final Codec<RecipeLockGroup> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("replace", false).forGetter(RecipeLockGroup::replace),
            ResourceLocation.CODEC.listOf().fieldOf("values").forGetter(RecipeLockGroup::values)
    ).apply(instance, RecipeLockGroup::new));
}
