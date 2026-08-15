package com.yuuhamu.researchlib.core.progress;

import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuuhamu.researchlib.core.event.ResearchNodeSelectedEvent;
import com.yuuhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import com.yuuhamu.researchlib.core.event.ResearchQueueChangedEvent;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuuhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The single window onto research progress read/write (design doc §6.9). Callers (BlockEntity,
 * menus, packet handlers) go through here; that this is backed by
 * {@link ResearchProgressSavedData} is an implementation detail hidden from them.
 */
public final class ResearchProgressStore {

    public static ScopeProgress get(ServerLevel overworld, UUID scopeKey) {
        return ResearchProgressSavedData.get(overworld).getOrCreate(scopeKey);
    }

    public static boolean isUnlocked(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        return get(overworld, scopeKey).unlockedNodes().contains(nodeId);
    }

    /**
     * Prerequisite check (§6.4 selection eligibility). Reads the {@link ResolvedResearchGraph}'s
     * effective prerequisites (§13.2/§13.6/§13.8), not the raw {@link ResearchNode#prerequisites()}:
     * a reference to a nonexistent or cycle-excluded node is already filtered out there, so an empty
     * effective list here correctly falls out as vacuously satisfied.
     */
    public static boolean prerequisitesMet(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (!ResearchDataManager.nodes().containsKey(nodeId) || graph.isExcluded(nodeId)
                || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return false;
        }
        ScopeProgress progress = get(overworld, scopeKey);
        // §13.4: a prerequisite belonging to a currently-disabled tree is treated exactly like a
        // reference to a nonexistent node (§13.2) - vacuously satisfied, not a permanent block.
        return graph.prerequisitesOf(nodeId).stream().allMatch(id ->
                progress.unlockedNodes().contains(id) || !ResearchTreeState.isNodeTreeEnabled(overworld, id));
    }

    /**
     * Sets the currently selected node (§6.4); does not itself validate prerequisites. Fires
     * {@link ResearchNodeSelectedEvent} (§15.5) - this is the "a player explicitly selected a node"
     * path (accepted {@code SelectNodePacket}); the auto-advance-from-queue path fires the same
     * event from {@link #advanceQueueToNextValidSelection}.
     */
    public static void select(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        data.getOrCreate(scopeKey).setSelectedNode(nodeId);
        data.markDirty();
        MinecraftForge.EVENT_BUS.post(new ResearchNodeSelectedEvent(overworld, scopeKey, nodeId));
    }

    public static void clearSelection(ServerLevel overworld, UUID scopeKey) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        data.getOrCreate(scopeKey).setSelectedNode(null);
        data.markDirty();
    }

    /** Appends {@code nodeId} to the queue if not already present. Fires {@link ResearchQueueChangedEvent} (§15.5) only when the queue actually changed. */
    public static void enqueue(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        if (!queue.contains(nodeId)) {
            queue.add(nodeId);
            data.markDirty();
            MinecraftForge.EVENT_BUS.post(new ResearchQueueChangedEvent(overworld, scopeKey, queue));
        }
    }

    /** Removes {@code nodeId} from the queue. Fires {@link ResearchQueueChangedEvent} (§15.5) only when the queue actually changed. */
    public static void removeFromQueue(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        if (queue.remove(nodeId)) {
            data.markDirty();
            MinecraftForge.EVENT_BUS.post(new ResearchQueueChangedEvent(overworld, scopeKey, queue));
        }
    }

    /**
     * Reorders the queue; ignored (no-op) unless {@code newOrder} contains exactly the same
     * elements. Fires {@link ResearchQueueChangedEvent} (§15.5) only when the reorder was applied.
     */
    public static void reorderQueue(ServerLevel overworld, UUID scopeKey, List<ResourceLocation> newOrder) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        if (Set.copyOf(queue).equals(Set.copyOf(newOrder))) {
            queue.clear();
            queue.addAll(newOrder);
            data.markDirty();
            MinecraftForge.EVENT_BUS.post(new ResearchQueueChangedEvent(overworld, scopeKey, queue));
        }
    }

    /**
     * Adds currency produced by the lab to the <b>currently selected node's own progress</b>
     * (design doc §6.3, 2026-08-14再改訂), then auto-unlocks that node if its full cost is now met
     * (§6.3), advancing the queue (§6.4) and firing unlock effects/events.
     *
     * <p><b>2026-08-14再改訂</b>: this used to add {@code amount} into a scope-wide shared currency
     * pool and compare that pool's balance against the selected node's cost. That let progress
     * banked while node A was selected silently count toward node B too, whenever both required the
     * same currency - which contradicts Factorio's actual behavior (progress is tracked per
     * technology and never transfers between technologies, confirmed against the official wiki, see
     * design doc §6.3). Currency is now credited directly to {@code selectedNode}'s own progress
     * bucket ({@link ScopeProgress#addNodeCurrency}), never to a shared pool. This is safe because
     * the lab only ever produces currency relevant to whichever node is currently selected in the
     * first place (§6.3's slot-relevance gate, unchanged), so there is no legitimate case where this
     * method is called without a node to credit.
     */
    public static void addCurrencyAndCheckUnlock(ServerLevel overworld, UUID scopeKey, ResourceLocation currency, long amount) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);

        Optional<ResourceLocation> selected = progress.selectedNode();
        if (selected.isEmpty()) {
            return; // defensive: the lab gates production on a selection already being present
        }
        ResourceLocation nodeId = selected.get();
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || graph.isExcluded(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return;
        }

        progress.addNodeCurrency(nodeId, currency, amount);
        data.markDirty();

        List<ResearchNode.CostEntry> effectiveCost = graph.costOf(nodeId);
        boolean allMet = effectiveCost.stream()
                .allMatch(entry -> progress.getNodeCurrency(nodeId, entry.currency()) >= entry.amount());
        if (!allMet) {
            return;
        }

        progress.clearNodeProgress(nodeId);
        progress.unlockedNodes().add(nodeId);
        progress.setSelectedNode(null);
        advanceQueueToNextValidSelection(overworld, scopeKey, progress);
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node);
    }

    /**
     * Attempts to unlock {@code nodeId} via its trigger condition (design doc §6.10, ユーザー要望
     * 2026-08-14): unlike {@link #addCurrencyAndCheckUnlock}, this bypasses the single-selection
     * queue (§6.4) entirely - a trigger node unlocks the instant its prerequisites are met and the
     * trigger fires, whether or not it is "selected" (it never can be - see
     * {@code SelectNodePacket}/{@code EnqueueNodePacket}, which refuse trigger nodes). Safe to call
     * repeatedly / redundantly (e.g. from {@code TriggerUnlockHandler} scanning every matching
     * node): a no-op once already unlocked. Returns {@code true} iff this call actually unlocked it.
     */
    public static boolean unlockViaTrigger(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || node.trigger().isEmpty() || graph.isExcluded(nodeId)
                || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return false;
        }
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        if (progress.unlockedNodes().contains(nodeId)) {
            return false;
        }
        if (!graph.prerequisitesOf(nodeId).stream().allMatch(id ->
                progress.unlockedNodes().contains(id) || !ResearchTreeState.isNodeTreeEnabled(overworld, id))) {
            return false;
        }

        progress.unlockedNodes().add(nodeId);
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node);
        return true;
    }

    /**
     * §15.2 admin {@code /research grant}: force-unlocks {@code nodeId} for {@code scopeKey}
     * without consuming any currency cost. No-op (returns {@code false}) if the node doesn't
     * exist, is cycle-excluded (§13.8), belongs to a currently-disabled tree (§13.4), or is
     * already unlocked. Clears any partial progress on the node and, if it was the current
     * selection, advances the queue - mirroring the normal unlock path
     * ({@link #addCurrencyAndCheckUnlock}) - then fires the same {@code unlocks} effects and
     * {@link ResearchNodeUnlockedEvent} a normal unlock would, so downstream side effects (item
     * grants, {@code locks}/{@code reveals} gating via {@code core.lock}, vanilla recipe-book sync)
     * apply exactly as they would through ordinary play.
     */
    public static boolean adminGrant(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || graph.isExcluded(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return false;
        }
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        if (progress.unlockedNodes().contains(nodeId)) {
            return false;
        }

        progress.clearNodeProgress(nodeId);
        progress.unlockedNodes().add(nodeId);
        progress.queue().remove(nodeId);
        if (progress.selectedNode().map(nodeId::equals).orElse(false)) {
            progress.setSelectedNode(null);
            advanceQueueToNextValidSelection(overworld, scopeKey, progress);
        }
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node);
        return true;
    }

    /**
     * §15.2 admin {@code /research revoke}: removes {@code nodeId} from {@code scopeKey}'s
     * unlocked set. Deliberately does <b>not</b> roll back {@code unlocks} effects (item grants,
     * fired events, etc.) - reversing those isn't generally well-defined - so this only makes
     * future gate checks (recipe/element/action locks, prerequisite checks) treat the node as
     * locked again; it is not a full undo. No-op (returns {@code false}) if the node wasn't
     * unlocked in the first place.
     */
    public static boolean adminRevoke(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        boolean removed = progress.unlockedNodes().remove(nodeId);
        if (removed) {
            data.markDirty();
        }
        return removed;
    }

    /**
     * §15.2 admin {@code /research reset}: wipes every field of {@code scopeKey}'s progress
     * (unlocked nodes, per-node currency progress, current selection, queue) back to a fresh
     * scope's state. Irreversible by design (§15.2 決定: 確認なしで即実行、取り消し操作は無し) -
     * the caller (the command) is responsible for warning the operator before/via the response.
     */
    public static void adminReset(ServerLevel overworld, UUID scopeKey) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        data.getOrCreate(scopeKey).resetAll();
        data.markDirty();
    }

    /**
     * Pops the queue into {@code selectedNode}, skipping over any entry that references a node ID
     * no longer present in the registry (design doc §6.11: datapack update deleted that node -
     * silently skip it here rather than selecting a now-nonexistent node; no logging, this is the
     * expected/unremarkable case per §6.11).
     *
     * <p>Fires {@link ResearchQueueChangedEvent} (§15.5) once per popped entry (whether skipped or
     * actually selected - both are a "consumption" of the queue's front per §15.5's description),
     * and {@link ResearchNodeSelectedEvent} when a popped entry is actually installed as the new
     * selection.</p>
     */
    private static void advanceQueueToNextValidSelection(ServerLevel overworld, UUID scopeKey, ScopeProgress progress) {
        while (!progress.queue().isEmpty()) {
            ResourceLocation next = progress.queue().remove(0);
            MinecraftForge.EVENT_BUS.post(new ResearchQueueChangedEvent(overworld, scopeKey, progress.queue()));
            if (ResearchDataManager.nodes().containsKey(next)) {
                progress.setSelectedNode(next);
                MinecraftForge.EVENT_BUS.post(new ResearchNodeSelectedEvent(overworld, scopeKey, next));
                return;
            }
        }
    }

    private static void applyUnlockEffects(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId, ResearchNode node) {
        for (ResearchUnlockEffect effect : node.unlocks()) {
            effect.apply(overworld, scopeKey, nodeId);
        }
        MinecraftForge.EVENT_BUS.post(new ResearchNodeUnlockedEvent(overworld, scopeKey, nodeId));
    }

    private ResearchProgressStore() {
    }
}
