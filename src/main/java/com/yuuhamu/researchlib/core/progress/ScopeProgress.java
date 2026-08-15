package com.yuuhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Mutable per-scope research progress (design doc §6.9): currency progress, unlocked node set,
 * currently selected node, and the research queue.
 *
 * <p><b>2026-08-14再改訂</b>: 通貨進捗は当初スコープ共有の単一{@code currencyPool}（{@code Map<currency,
 * amount>}）として保持していたが、これはFactorio本家の実際の挙動（技術ごとに投入済み科学パックの消費
 * 進捗を個別保存し、他の技術には一切流用しない、design doc §6.3引用参照）と食い違うことが判明したため、
 * ノードIDをキーとする{@link #nodeProgress}へ構造を改めた。あるノードに投入された通貨は、そのノード
 * 専用の進捗としてのみ記録され、同じ通貨を要求する別のノードには一切流用されない。
 */
public final class ScopeProgress {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** nodeId -> (currencyId -> そのノードに投入済みの蓄積量)。§6.3・§6.9参照。 */
    private final Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = new HashMap<>();
    private final Set<ResourceLocation> unlockedNodes = new HashSet<>();
    private ResourceLocation selectedNode;
    private final List<ResourceLocation> queue = new ArrayList<>();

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

    /** Read-only view of the full node-progress map (used by the S2C sync packet, §6.9). */
    public Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress() {
        return nodeProgress;
    }

    /**
     * Adds {@code amount} of {@code currency} to {@code nodeId}'s own progress, clamping on
     * overflow (§7.4 safety clamp #3). This is the only place currency progress is recorded -
     * it is never shared with, or drawn from, any other node's progress.
     */
    public void addNodeCurrency(ResourceLocation nodeId, ResourceLocation currency, long amount) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.computeIfAbsent(nodeId, k -> new HashMap<>());
        perCurrency.merge(currency, amount, (existing, added) -> {
            long sum = existing + added;
            return sum < existing ? Long.MAX_VALUE : sum;
        });
    }

    /** {@code nodeId}'s own accumulated progress for {@code currency} (0 if never contributed to). */
    public long getNodeCurrency(ResourceLocation nodeId, ResourceLocation currency) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.get(nodeId);
        return perCurrency == null ? 0L : perCurrency.getOrDefault(currency, 0L);
    }

    /** Discards {@code nodeId}'s progress entry entirely (called once it unlocks - §6.3, no longer needed). */
    public void clearNodeProgress(ResourceLocation nodeId) {
        nodeProgress.remove(nodeId);
    }

    /**
     * §15.2 admin {@code /research reset}: wipes every field back to a fresh scope's state
     * (unlocked nodes, per-node currency progress, current selection, queue). Does not itself
     * mark the backing {@link ResearchProgressSavedData} dirty or trigger a client resync - the
     * caller ({@link ResearchProgressStore#adminReset}) is responsible for that.
     */
    public void resetAll() {
        nodeProgress.clear();
        unlockedNodes.clear();
        selectedNode = null;
        queue.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();

        CompoundTag progressTag = new CompoundTag();
        nodeProgress.forEach((nodeId, perCurrency) -> {
            CompoundTag perCurrencyTag = new CompoundTag();
            perCurrency.forEach((currency, amount) -> perCurrencyTag.putLong(currency.toString(), amount));
            progressTag.put(nodeId.toString(), perCurrencyTag);
        });
        tag.put("node_progress", progressTag);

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

    /**
     * Loads progress from NBT. §6.11 data-integrity handling: if the persisted {@code selected_node}
     * references a node ID that no longer exists in the currently loaded registry (e.g. a datapack
     * update removed/renamed it between server runs), it is dropped rather than kept as a dangling
     * selection - left {@code null} here, INFO-logged (this is an expected, unremarkable consequence
     * of a datapack change, not a warning-worthy anomaly). Likewise, any {@code node_progress} entry
     * keyed by a node ID that no longer exists is discarded (INFO-logged, same reasoning) - unlike
     * {@code unlocked_nodes} (kept indefinitely as an achievement record, §6.11), a deleted node's
     * partial progress has no further use since it can never be resumed unless the node comes back.
     * {@code unlocked_nodes} and {@code queue} entries are intentionally NOT filtered here: an
     * unlocked node staying "unlocked" even if later removed from the datapack is harmless and
     * desirable (already-granted progress/rewards should not be revoked), and queue entries
     * referencing deleted nodes are already skipped transparently by {@link ResearchProgressStore}'s
     * queue-advance logic (§6.11) without needing to be scrubbed here.
     */
    public static ScopeProgress load(CompoundTag tag) {
        ScopeProgress progress = new ScopeProgress();

        CompoundTag progressTag = tag.getCompound("node_progress");
        for (String nodeKey : progressTag.getAllKeys()) {
            ResourceLocation nodeId = ResourceLocation.tryParse(nodeKey);
            if (nodeId == null) {
                continue;
            }
            if (!ResearchDataManager.nodes().containsKey(nodeId)) {
                LOGGER.info("research_lib: discarding stored progress for node {} which no longer exists in the loaded data", nodeId);
                continue;
            }
            CompoundTag perCurrencyTag = progressTag.getCompound(nodeKey);
            Map<ResourceLocation, Long> perCurrency = new HashMap<>();
            for (String currencyKey : perCurrencyTag.getAllKeys()) {
                ResourceLocation currencyId = ResourceLocation.tryParse(currencyKey);
                if (currencyId != null) {
                    perCurrency.put(currencyId, perCurrencyTag.getLong(currencyKey));
                }
            }
            progress.nodeProgress.put(nodeId, perCurrency);
        }

        ListTag unlocked = tag.getList("unlocked_nodes", Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(unlocked.getString(i));
            if (id != null) {
                progress.unlockedNodes.add(id);
            }
        }
        if (tag.contains("selected_node")) {
            ResourceLocation selected = ResourceLocation.tryParse(tag.getString("selected_node"));
            if (selected != null && !ResearchDataManager.nodes().containsKey(selected)) {
                LOGGER.info("research_lib: previously selected node {} no longer exists in the loaded data; clearing selection", selected);
            } else {
                progress.selectedNode = selected;
            }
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
