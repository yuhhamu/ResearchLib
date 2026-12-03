package com.yuhhamu.researchlib.core.tree;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Persists the world's explicit research-tree enable/disable choices (design doc §13.4/§13.9),
 * attached once to the overworld ({@code ResearchProgressSavedData}/{@code
 * ResearchTreeSelectionSavedData} sit at the same layer, §6.9). Two distinct sources can populate
 * an entry here: the (§13.5, now implemented) world-creation-screen tab ({@code
 * client.ResearchTreeSelectionScreen}, applied once by {@code ModEventHandler} via {@code
 * PendingWorldTreeSelection} on a fresh world's first start) writing the player's one-time choice,
 * and the {@code /research tree enable/disable} admin command (§15.2, {@code ResearchCommand})
 * overriding it later. Both go through {@link #setExplicit}.
 *
 * <p>An ID with no entry here has simply never been explicitly decided (e.g. a tree added by a mod
 * installed after this world was created, §13.9 priority tier 4, or a world whose creation skipped
 * the selection screen entirely, §13.5) - callers fall back to the tree's own {@code research_tree}
 * JSON {@code default_enabled} in that case, not to some stored default here.</p>
 */
public final class ResearchTreeSelectionSavedData extends SavedData {

    private static final String DATA_NAME = "research_lib_tree_selection";

    private final Map<ResourceLocation, Boolean> explicitState = new HashMap<>();

    public static ResearchTreeSelectionSavedData get(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                ResearchTreeSelectionSavedData::load,
                ResearchTreeSelectionSavedData::new,
                DATA_NAME
        );
    }

    public Optional<Boolean> explicitState(ResourceLocation treeId) {
        return Optional.ofNullable(explicitState.get(treeId));
    }

    public void setExplicit(ResourceLocation treeId, boolean enabled) {
        explicitState.put(treeId, enabled);
        setDirty();
    }

    /**
     * True if no tree has ever been explicitly decided for this world yet. {@code ModEventHandler}
     * uses this as the "is this world's first start" signal for applying a pending world-creation
     * choice exactly once (§13.1) - once anything has been written here (by the creation screen or
     * by the admin command), this returns false forever for this world.
     */
    public boolean isEmpty() {
        return explicitState.isEmpty();
    }

    private static ResearchTreeSelectionSavedData load(CompoundTag tag) {
        ResearchTreeSelectionSavedData data = new ResearchTreeSelectionSavedData();
        ListTag list = tag.getList("trees", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation id = new ResourceLocation(entry.getString("id"));
            data.explicitState.put(id, entry.getBoolean("enabled"));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        explicitState.forEach((id, enabled) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", id.toString());
            entry.putBoolean("enabled", enabled);
            list.add(entry);
        });
        tag.put("trees", list);
        return tag;
    }
}
