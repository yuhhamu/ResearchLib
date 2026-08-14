package com.yuuhamu.researchlib.core.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * SavedData tracking which "scope" (design doc §6.5) placed which vanilla furnace-family/campfire
 * block, keyed by {@link GlobalPos} across all dimensions (design doc §12.5, Mixin introduction
 * 2026-08-14). Attached once to the overworld, mirroring {@code ResearchProgressSavedData}'s
 * pattern — an arbitrary but consistent single storage anchor, independent of which dimension the
 * tracked block actually sits in.
 *
 * <p>Populated by {@link VanillaStationPlacementHandler} on {@code BlockEvent.EntityPlaceEvent} /
 * cleared on {@code BlockEvent.BreakEvent}. A position with no recorded scope (never placed via a
 * tracked event — e.g. a pre-existing world block from before this feature, or a dispenser-placed
 * block, which fires no {@code EntityPlaceEvent}) is treated as unscoped: {@link
 * VanillaStationCraftGate} fails open (does not restrict) for unscoped positions, by design, to
 * avoid breaking existing worlds or mechanisms this feature was never meant to police.</p>
 */
public final class VanillaStationScopeRegistry extends SavedData {

    private static final String DATA_NAME = "research_lib_vanilla_station_scopes";

    private final Map<GlobalPos, UUID> scopes = new HashMap<>();

    public static VanillaStationScopeRegistry get(ServerLevel overworld) {
        // 1.20.1's SavedData#computeIfAbsent takes load/new-instance as two separate arguments
        // (same pattern as ResearchProgressSavedData; the combined SavedData.Factory<T> wrapper is
        // a later-version API).
        return overworld.getDataStorage().computeIfAbsent(
                VanillaStationScopeRegistry::load,
                VanillaStationScopeRegistry::new,
                DATA_NAME
        );
    }

    public void record(GlobalPos pos, UUID scopeKey) {
        scopes.put(pos, scopeKey);
        setDirty();
    }

    public void clear(GlobalPos pos) {
        if (scopes.remove(pos) != null) {
            setDirty();
        }
    }

    public Optional<UUID> get(GlobalPos pos) {
        return Optional.ofNullable(scopes.get(pos));
    }

    private static VanillaStationScopeRegistry load(CompoundTag tag) {
        VanillaStationScopeRegistry data = new VanillaStationScopeRegistry();
        ListTag list = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation dimId = ResourceLocation.tryParse(entry.getString("dim"));
            if (dimId == null) {
                continue;
            }
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimId);
            BlockPos pos = new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"));
            UUID scopeKey = entry.getUUID("scope");
            data.scopes.put(GlobalPos.of(dimension, pos), scopeKey);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        scopes.forEach((globalPos, scopeKey) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dim", globalPos.dimension().location().toString());
            entry.putInt("x", globalPos.pos().getX());
            entry.putInt("y", globalPos.pos().getY());
            entry.putInt("z", globalPos.pos().getZ());
            entry.putUUID("scope", scopeKey);
            list.add(entry);
        });
        tag.put("entries", list);
        return tag;
    }
}
