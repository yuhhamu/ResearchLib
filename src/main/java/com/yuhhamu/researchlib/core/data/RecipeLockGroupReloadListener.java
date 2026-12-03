package com.yuhhamu.researchlib.core.data;

/**
 * data/&lt;namespace&gt;/recipe_lock_group/&lt;id&gt;.json reload listener (design doc §24.2.2).
 * Must be registered (see {@link ResearchDataManager#onAddReloadListeners}) before {@link
 * ResearchNodeReloadListener} - {@code research_lib:recipe}'s Codec resolves {@code group}
 * references against {@link ResearchDataManager#recipeLockGroups()} synchronously while decoding
 * {@code research_node} JSON, so this listener's {@code apply()} must have already populated that
 * map by then (guaranteed by {@code PreparableReloadListener}'s strict per-listener apply
 * ordering).
 */
public final class RecipeLockGroupReloadListener extends AbstractCodecReloadListener<RecipeLockGroup> {
    public RecipeLockGroupReloadListener() {
        super(RecipeLockGroup.CODEC, "recipe_lock_group", "recipe lock groups");
    }
}
