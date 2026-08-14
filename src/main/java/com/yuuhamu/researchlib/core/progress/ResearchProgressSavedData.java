package com.yuuhamu.researchlib.core.progress;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Single SavedData store for all research progress, attached once to the overworld (design doc
 * §6.9). Internally keyed by "scope key" (team UUID / fixed server-wide UUID / player UUID,
 * resolved by {@link ResearchScopeResolver}), independent of how many kinds of scopes exist.
 */
public final class ResearchProgressSavedData extends SavedData {

    private static final String DATA_NAME = "research_lib_progress";

    private final Map<UUID, ScopeProgress> scopes = new HashMap<>();

    public static ResearchProgressSavedData get(ServerLevel overworld) {
        // MC 1.20.1's SavedData#computeIfAbsent takes the load-from-tag and new-instance functions
        // as two separate arguments (the combined SavedData.Factory<T> wrapper is a later-version API).
        return overworld.getDataStorage().computeIfAbsent(
                ResearchProgressSavedData::load,
                ResearchProgressSavedData::new,
                DATA_NAME
        );
    }

    public ScopeProgress getOrCreate(UUID scopeKey) {
        return scopes.computeIfAbsent(scopeKey, key -> {
            setDirty();
            return new ScopeProgress();
        });
    }

    public void markDirty() {
        setDirty();
    }

    private static ResearchProgressSavedData load(CompoundTag tag) {
        ResearchProgressSavedData data = new ResearchProgressSavedData();
        ListTag list = tag.getList("scopes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID key = entry.getUUID("scope_key");
            data.scopes.put(key, ScopeProgress.load(entry.getCompound("progress")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        scopes.forEach((key, progress) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("scope_key", key);
            entry.put("progress", progress.save());
            list.add(entry);
        });
        tag.put("scopes", list);
        return tag;
    }
}
