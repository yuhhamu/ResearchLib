package com.yuuhamu.researchlib.core.progress;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Mutable per-scope research progress (design doc §6.9): currency pool, unlocked node set,
 * currently selected node, and the research queue.
 */
public final class ScopeProgress {

    private final Map<ResourceLocation, Long> currencyPool = new HashMap<>();
    private final Set<ResourceLocation> unlockedNodes = new HashSet<>();
    private ResourceLocation selectedNode;
    private final List<ResourceLocation> queue = new ArrayList<>();

    public Map<ResourceLocation, Long> currencyPool() {
        return currencyPool;
    }

    public Set<ResourceLocation> unlockedNodes() {
        return unlockedNodes;
    }

    public Optional<ResourceLocation> selectedNode() {
        return Optional.ofNullable(selectedNode);
    }

    public void setSelectedNode(ResourceLocation node) {
        this.selectedNode = node;
    }

    public List<ResourceLocation> queue() {
        return queue;
    }

    /** Adds {@code amount} to the pool for {@code currency}, clamping on overflow (§7.4 safety clamp #3). */
    public void addCurrency(ResourceLocation currency, long amount) {
        currencyPool.merge(currency, amount, (existing, added) -> {
            long sum = existing + added;
            return sum < existing ? Long.MAX_VALUE : sum;
        });
    }

    public long getCurrency(ResourceLocation currency) {
        return currencyPool.getOrDefault(currency, 0L);
    }

    public void spendCurrency(ResourceLocation currency, long amount) {
        currencyPool.merge(currency, -amount, Long::sum);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag pool = new CompoundTag();
        currencyPool.forEach((id, amount) -> pool.putLong(id.toString(), amount));
        tag.put("currency_pool", pool);

        ListTag unlocked = new ListTag();
        unlockedNodes.forEach(id -> unlocked.add(StringTag.valueOf(id.toString())));
        tag.put("unlocked_nodes", unlocked);

        if (selectedNode != null) {
            tag.putString("selected_node", selectedNode.toString());
        }

        ListTag queueTag = new ListTag();
        queue.forEach(id -> queueTag.add(StringTag.valueOf(id.toString())));
        tag.put("queue", queueTag);

        return tag;
    }

    public static ScopeProgress load(CompoundTag tag) {
        ScopeProgress progress = new ScopeProgress();
        CompoundTag pool = tag.getCompound("currency_pool");
        for (String key : pool.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null) {
                progress.currencyPool.put(id, pool.getLong(key));
            }
        }
        ListTag unlocked = tag.getList("unlocked_nodes", Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(unlocked.getString(i));
            if (id != null) {
                progress.unlockedNodes.add(id);
            }
        }
        if (tag.contains("selected_node")) {
            progress.selectedNode = ResourceLocation.tryParse(tag.getString("selected_node"));
        }
        ListTag queueTag = tag.getList("queue", Tag.TAG_STRING);
        for (int i = 0; i < queueTag.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(queueTag.getString(i));
            if (id != null) {
                progress.queue.add(id);
            }
        }
        return progress;
    }
}
