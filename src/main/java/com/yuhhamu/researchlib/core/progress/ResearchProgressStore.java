package com.yuhhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuhhamu.researchlib.core.event.ResearchNodeSelectedEvent;
import com.yuhhamu.researchlib.core.event.ResearchNodeRevokedEvent;
import com.yuhhamu.researchlib.core.event.ResearchNodeUnlockedEvent;
import com.yuhhamu.researchlib.core.event.ResearchQueueChangedEvent;
import com.yuhhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import com.yuhhamu.researchlib.network.NetworkHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The single window onto research progress read/write (design doc §6.9). Callers (BlockEntity,
 * menus, packet handlers) go through here; that this is backed by
 * {@link ResearchProgressSavedData} is an implementation detail hidden from them.
 *
 * <p><b>§60 (2026-09-08)</b>: "現在研究中のノード" is no longer a separate field - it is the research
 * queue's head ({@link ScopeProgress#activeNode()}). Every mutation below therefore goes through the
 * queue, and each one reports a head change as a {@link ResearchNodeSelectedEvent} exactly as the
 * old explicit selection path did (see {@link #postQueueChange}).</p>
 */
public final class ResearchProgressStore {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static ScopeProgress get(ServerLevel overworld, UUID scopeKey) {
        return ResearchProgressSavedData.get(overworld).getOrCreate(scopeKey);
    }

    public static boolean isUnlocked(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        return get(overworld, scopeKey).unlockedNodes().contains(nodeId);
    }

    /** §60: the node currently being researched for {@code scopeKey} - i.e. its queue's head. */
    public static Optional<ResourceLocation> activeNode(ServerLevel overworld, UUID scopeKey) {
        return get(overworld, scopeKey).activeNode();
    }

    /**
     * Prerequisite check (§6.4 selection eligibility). Reads the {@link ResolvedResearchGraph}'s
     * effective prerequisites (§13.2/§13.6/§13.8), not the raw {@link ResearchNode#prerequisites()}:
     * a reference to a nonexistent or cycle-excluded node is already filtered out there, so an empty
     * effective list here correctly falls out as vacuously satisfied.
     *
     * <p>§60: this is no longer only a "may the player select this?" gate - it is now also the
     * runtime gate the lab/bench consult every tick, because the queue's head can be a node whose
     * prerequisites are not met yet; such a node simply does not progress (no packs consumed, no
     * power drawn). §61 makes that rarer - a drag that would put a node in front of its own
     * prerequisites is corrected by {@link #normalizeQueueOrder} - but not impossible (a
     * prerequisite can be revoked with {@code /research revoke}, or a tree re-enabled, after the
     * queue was built), so the gate stays.</p>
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
     * §72 (2026-09-10): outcome of asking the queue to take one more entry for a node. Anything but
     * {@link #ADDED} names the reason, so the packet handler can put it on the sender's action bar
     * instead of the request vanishing without explanation (§72の要件「無言で無視せず理由が分かる」).
     */
    public enum QueueAddResult {
        /** The entry was (or can be) appended. */
        ADDED,
        /** A node without {@code levels} is already in the queue - it has exactly one level to research. */
        ALREADY_QUEUED,
        /** A finite levelled node already has every remaining level queued ({@code completed + queued == max_level}). */
        MAX_LEVEL_QUEUED,
        /** An infinite node hit {@link ScopeProgress#MAX_QUEUE_OCCURRENCES}. */
        REPEAT_LIMIT,
        /** The whole queue hit {@link ScopeProgress#MAX_QUEUE_SIZE}. */
        QUEUE_FULL,
        /** The node does not exist / is cycle-excluded / is a trigger node / its tree is disabled. */
        NOT_RESEARCHABLE;

        public boolean added() {
            return this == ADDED;
        }

        /**
         * §72: the action-bar line explaining a refusal, or {@code null} when there is nothing worth
         * telling the player. {@link #NOT_RESEARCHABLE} is deliberately silent: it covers a node the
         * UI never offers in the first place (a trigger node, a cycle-excluded one, one whose tree is
         * off), so a message there would only ever be the answer to a hand-crafted packet.
         */
        public String messageKey() {
            return switch (this) {
                case ADDED, NOT_RESEARCHABLE -> null;
                case ALREADY_QUEUED -> "research_lib.queue.already_queued";
                case MAX_LEVEL_QUEUED -> "research_lib.queue.max_level_queued";
                case REPEAT_LIMIT -> "research_lib.queue.repeat_limit";
                case QUEUE_FULL -> "research_lib.queue.full";
            };
        }
    }

    /**
     * §72: may one more entry for {@code nodeId} go into {@code scopeKey}'s queue right now?
     *
     * <p>The queue became a multiset in §72 - Factorio lets a levelled technology be queued again
     * and again, each entry standing for the next level - so "is it already in the queue" stopped
     * being the right question. What bounds it instead is
     * {@link ScopeProgress#queueOccurrenceLimit}: 1 for an ordinary node (unchanged behaviour),
     * {@code max_level - completed} for a finite levelled one, and
     * {@link ScopeProgress#MAX_QUEUE_OCCURRENCES} for an infinite one (an unbounded node would
     * otherwise let a held-down key build a queue no packet could carry).</p>
     */
    public static QueueAddResult canAddToQueue(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || node.trigger().isPresent() || graph.isExcluded(nodeId)
                || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return QueueAddResult.NOT_RESEARCHABLE;
        }
        ScopeProgress progress = get(overworld, scopeKey);
        if (progress.queue().size() >= ScopeProgress.MAX_QUEUE_SIZE) {
            return QueueAddResult.QUEUE_FULL;
        }
        int limit = ScopeProgress.queueOccurrenceLimit(node, progress.getCompletedLevels(nodeId));
        if (progress.countInQueue(nodeId) < limit) {
            return QueueAddResult.ADDED;
        }
        if (node.levels().isEmpty()) {
            return QueueAddResult.ALREADY_QUEUED;
        }
        return node.levels().get().infinite() ? QueueAddResult.REPEAT_LIMIT : QueueAddResult.MAX_LEVEL_QUEUED;
    }

    /**
     * §72: turns the "repeat this infinite research" flag on/off for {@code nodeId}
     * ({@code ToggleRepeatPacket}, the 🔁 chip on the queue card). Refused - {@code false}, no state
     * change - for anything that is not an <b>infinite</b> levelled node, so the flag set can never
     * hold a node whose card would not show the toggle. Returns {@code true} when the flag now holds
     * {@code repeat}.
     */
    public static boolean setRepeat(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId, boolean repeat) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null || node.levels().map(levels -> !levels.infinite()).orElse(true)) {
            return false;
        }
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        if (progress.isRepeat(nodeId) != repeat) {
            progress.setRepeat(nodeId, repeat);
            data.markDirty();
            syncScope(overworld, scopeKey); // §81: only when the flag actually moved (§81 対応項目[10])
        }
        return true;
    }

    /** §72: flips {@link #setRepeat} for {@code nodeId}; no-op on a non-infinite node. */
    public static boolean toggleRepeat(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        return setRepeat(overworld, scopeKey, nodeId, !get(overworld, scopeKey).isRepeat(nodeId));
    }

    /**
     * §60 "研究開始": makes {@code nodeId} the node being researched, i.e. moves it to the queue's
     * head, and - per the 2026-09-08 user request "前提が必要な研究を研究開始した時、前提を自動でキュー
     * に入れ" - puts every still-missing prerequisite of it in front of it, deepest first
     * ({@link #collectMissingPrerequisiteChain}). Any of those nodes already sitting elsewhere in the
     * queue is *moved*, never duplicated.
     */
    public static QueueAddResult startResearch(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        ResourceLocation oldHead = progress.activeNode().orElse(null);

        // §72: with duplicates legal, "start" has to mean MOVE one entry to the head, never clone
        // one - otherwise pressing 研究開始 on a levelled node already queued three times would
        // quietly make it four. An entry already present is therefore moved; only a node with no
        // entry at all consumes a fresh slot (and is refused when its cap is reached).
        boolean present = queue.contains(nodeId);
        QueueAddResult result = present ? QueueAddResult.ADDED : canAddToQueue(overworld, scopeKey, nodeId);
        if (!result.added()) {
            return result;
        }

        List<ResourceLocation> plan = collectMissingPrerequisiteChain(overworld, scopeKey, nodeId);

        // §81 (2026-10-31): the auto-queued prerequisite chain used to be appended with no regard for
        // MAX_QUEUE_SIZE, so "start research" on a deep node could push the queue past the cap -
        // whereupon ScopeProgress.load() truncated it and the player lost the tail on the next
        // relog. The whole operation is refused up front instead, with the same QUEUE_FULL the
        // player already sees from the ordinary enqueue path.
        if (projectedQueueSize(queue, plan, present) > ScopeProgress.MAX_QUEUE_SIZE) {
            return QueueAddResult.QUEUE_FULL;
        }

        List<ResourceLocation> before = List.copyOf(queue);
        // remove(Object) drops the FIRST occurrence only, so a prerequisite queued several times
        // (it can itself be a levelled node) keeps its remaining levels where the player put them.
        for (ResourceLocation queued : plan) {
            queue.remove(queued);
        }
        if (present) {
            queue.remove(nodeId);
        }
        plan.add(nodeId);
        queue.addAll(0, plan);
        // §61: idempotent here (the plan already carries every missing prerequisite of nodeId ahead
        // of it, and removeAll pulled those out of the tail), but running it keeps "the stored queue
        // is always dependency-ordered" a property of the store rather than of each caller.
        normalizeQueueOrder(queue);
        if (!before.equals(queue)) {
            data.markDirty();
            postQueueChange(overworld, scopeKey, progress, oldHead);
        }
        return QueueAddResult.ADDED;
    }

    /**
     * §60 "キューに追加": appends {@code nodeId} - preceded by its still-missing prerequisites,
     * deepest first - to the back of the queue. Entries already present anywhere in the queue are
     * left where they are and never duplicated: appending must not disturb an ordering the player
     * set by hand. §61: the one exception is {@link #normalizeQueueOrder}, which afterwards moves an
     * entry only when it has to sit in front of something that depends on it.
     */
    public static QueueAddResult enqueueWithPrerequisites(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        ResourceLocation oldHead = progress.activeNode().orElse(null);

        QueueAddResult result = canAddToQueue(overworld, scopeKey, nodeId);
        boolean present = queue.contains(nodeId);
        if (!result.added() && !present) {
            return result; // nothing to add and nothing already queued that needs its prerequisites
        }

        List<ResourceLocation> plan = collectMissingPrerequisiteChain(overworld, scopeKey, nodeId);

        // §81: see startResearch - the prerequisite chain is checked against MAX_QUEUE_SIZE as a
        // whole. The old per-entry `queue.size() < MAX_QUEUE_SIZE` guard below silently enqueued a
        // PARTIAL chain (and then appended the target behind the prerequisites it still lacked),
        // which is strictly worse than refusing: the queue could not progress and nothing said why.
        if (projectedQueueSize(queue, plan, !result.added()) > ScopeProgress.MAX_QUEUE_SIZE) {
            return QueueAddResult.QUEUE_FULL;
        }

        List<ResourceLocation> before = List.copyOf(queue);
        // §72: prerequisites are still de-duplicated. One entry of a prerequisite is all that a
        // dependant needs (level 1 is what unlocks it); queueing extra levels of a prerequisite is a
        // decision only the player makes, by adding it again themselves.
        for (ResourceLocation id : plan) {
            if (!queue.contains(id)) {
                queue.add(id);
            }
        }
        // §72: the target itself is appended even when it is already in the queue - that is exactly
        // what makes "add the same levelled research again" stack up its next level, Factorio-style.
        if (result.added()) {
            queue.add(nodeId);
        }
        // §61: appending can genuinely produce an out-of-order queue - e.g. the player had already
        // queued B by hand, dequeued its prerequisite A, then re-added A, which lands behind B. The
        // normalization below pulls A back in front of B (§61.2).
        normalizeQueueOrder(queue);
        if (!before.equals(queue)) {
            data.markDirty();
            postQueueChange(overworld, scopeKey, progress, oldHead);
        }
        return result;
    }

    /** Appends one entry for {@code nodeId} to the queue, without touching prerequisites (external
     * API). §72: bounded by {@link #canAddToQueue} rather than by "not already present", so a
     * levelled node can be stacked here too; returns {@code false} when the cap refused it. */
    public static boolean enqueue(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        ResourceLocation oldHead = progress.activeNode().orElse(null);
        if (!canAddToQueue(overworld, scopeKey, nodeId).added()) {
            return false;
        }
        queue.add(nodeId);
        // §61: this entry point takes no responsibility for prerequisites, so an appended node
        // can easily land in front of one already queued that depends on it - normalize.
        normalizeQueueOrder(queue);
        data.markDirty();
        postQueueChange(overworld, scopeKey, progress, oldHead);
        return true;
    }

    /**
     * Removes {@code nodeId} from the queue. Fires {@link ResearchQueueChangedEvent} (§15.5) only
     * when the queue actually changed.
     *
     * <p>§72: with duplicates legal this drops the <b>last</b> occurrence - the highest queued level,
     * i.e. "cancel one level", which is what the id-only removal paths (right-click on a canvas /
     * grid card, the external API) mean. Removing one specific card goes through
     * {@link #removeQueueEntry} with its index instead.</p>
     */
    public static void removeFromQueue(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        removeQueueEntry(overworld, scopeKey, nodeId, -1);
    }

    /**
     * §72: removes exactly one queue entry - the one at {@code index} when {@code index >= 0}, or the
     * last occurrence of {@code nodeId} when it is negative.
     *
     * <p>The index is verified against the authoritative queue ({@code queue.get(index)} must be
     * {@code nodeId}) before anything is removed, so a stale client snapshot deletes nothing rather
     * than deleting the wrong card - the same "validate, else no-op with a debug log" stance
     * {@link #reorderQueue} takes. That check is what makes "which occurrence does the red × delete"
     * unambiguous now that the same node can sit in the queue several times.</p>
     */
    public static void removeQueueEntry(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId, int index) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        ResourceLocation oldHead = progress.activeNode().orElse(null);
        int target;
        if (index < 0) {
            target = queue.lastIndexOf(nodeId);
        } else if (index < queue.size() && nodeId.equals(queue.get(index))) {
            target = index;
        } else {
            LOGGER.debug("research_lib: rejecting dequeue of {} at index {} - queue holds {}", nodeId, index, queue);
            return;
        }
        if (target < 0) {
            return;
        }
        queue.remove(target);
        data.markDirty();
        postQueueChange(overworld, scopeKey, progress, oldHead);
    }

    /**
     * §60 drag-reorder ({@code ReorderQueuePacket}): replaces the queue with {@code newOrder},
     * which must be a pure <b>permutation</b> of the current queue - same length, same element set,
     * no duplicates. Anything else (a client that adds, drops or repeats an entry, or one working
     * from a stale queue snapshot) is rejected outright with a debug log and no state change,
     * so this packet can never be used as a back door for enqueueing/dequeueing without the
     * validation {@code EnqueueNodePacket}/{@code DequeueNodePacket} apply.
     *
     * <p>Because the head is by definition the node being researched (§60), a reorder that moves a
     * different node to the front <i>is</i> a research switch, and fires
     * {@link ResearchNodeSelectedEvent} accordingly. Per-node progress is keyed by node ID
     * ({@link ScopeProgress#nodeProgress}), so nothing accumulated on the previous head is lost.</p>
     *
     * <p><b>§61 (2026-09-08)</b>: the accepted permutation is then run through
     * {@link #normalizeQueueOrder} before being stored, so dragging a node in front of one of its
     * prerequisites pulls that prerequisite (transitively) along in front of it instead of leaving a
     * queue that cannot progress. What actually gets stored is therefore not always byte-for-byte
     * what the client asked for - which is fine, and by design: the client edits no local copy and
     * renders straight off the {@code SyncProgressPacket} the packet handler broadcasts afterwards,
     * so the corrected order is what the player sees land.</p>
     */
    public static void reorderQueue(ServerLevel overworld, UUID scopeKey, List<ResourceLocation> newOrder) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        List<ResourceLocation> queue = progress.queue();
        ResourceLocation oldHead = progress.activeNode().orElse(null);

        // §72: the queue is a multiset now (one entry per level of a levelled node), so the check is
        // MULTISET equality rather than §60's "same set and no duplicates". It is exactly as strict:
        // the payload must contain every current entry the same number of times, so this packet still
        // cannot add, drop or clone an entry behind EnqueueNodePacket/DequeueNodePacket's back.
        if (!sameMultiset(newOrder, queue)) {
            LOGGER.debug("research_lib: rejecting queue reorder for scope {} - {} is not a permutation of {}",
                    scopeKey, newOrder, queue);
            return;
        }
        List<ResourceLocation> normalized = new ArrayList<>(newOrder);
        normalizeQueueOrder(normalized);
        if (queue.equals(normalized)) {
            return; // no-op reorder (dropped a card back where it came from, or fully corrected back)
        }
        queue.clear();
        queue.addAll(normalized);
        data.markDirty();
        postQueueChange(overworld, scopeKey, progress, oldHead);
    }

    /**
     * §61 (2026-09-08, ユーザー要望「前提となっているノードより前に移動する場合は、移動したのち前提と
     * なっているノードを移動したノードより前に配置するようにしてください」): rewrites {@code queue}
     * in place into the closest dependency-correct ordering to the one given - a <b>stable
     * topological normalization</b>.
     *
     * <p>Method: walk the requested order front to back and, before emitting a node, recursively
     * emit the prerequisites of it that are <i>themselves in the queue</i> and not yet emitted. That
     * yields both properties at once - every prerequisite precedes the node that needs it, and any
     * pair the dependency graph does not constrain stays in exactly the order the player asked for.
     * It replaces §60's "never rewrite an explicit user ordering" policy, which left a node dragged
     * in front of its prerequisite parked at the head unable to progress.</p>
     *
     * <p>Prerequisites come from {@link ResolvedResearchGraph#prerequisitesOf} (§13.2/§13.6/§13.8),
     * never from anything the client sent - {@code ReorderQueuePacket} carries node IDs only, and
     * they have already been checked to be a permutation of the authoritative queue before this
     * runs. Prerequisites that are not in the queue are ignored (already unlocked, or simply not
     * queued): only the relative order of queued entries is at stake here.</p>
     *
     * <p><b>Cycle guard</b>: {@code onStack} makes an entry currently being expanded a no-op if it is
     * reached again, so a cyclic prerequisite chain terminates instead of recursing forever - the
     * same belt-and-braces the §60 auto-queue applies, {@link ResolvedResearchGraph} having already
     * excluded cyclic nodes. As a final safety net the rewrite is skipped entirely unless the result
     * is the same size as the input.</p>
     *
     * <p><b>§72 (2026-09-10) - duplicates.</b> The queue became a multiset, and the §61 algorithm
     * keyed its {@code emitted} set by <b>node id</b>: with the same node present twice it emitted
     * that node once, the size check fired, and normalization silently turned into a permanent no-op
     * for any queue holding a repeated levelled research. It now walks <b>indices</b> instead, with
     * two ordering rules per entry: (1) every earlier occurrence of the same node is emitted first,
     * so level N can never end up behind level N+1; (2) the <b>first</b> occurrence of each queued
     * prerequisite is emitted first - the first one is what actually unlocks the dependant, so a
     * dependant is not dragged behind a prerequisite's later, optional levels. Every index is emitted
     * exactly once, so the output length always equals the input length.</p>
     *
     * <p>Idempotent: an already dependency-ordered queue is returned unchanged, which is why every
     * queue-mutating path above can simply call it.</p>
     *
     * @return {@code true} if the ordering actually changed
     */
    private static boolean normalizeQueueOrder(List<ResourceLocation> queue) {
        if (queue.size() < 2) {
            return false;
        }
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        int size = queue.size();
        // §72: the index of each node's FIRST entry - the one that satisfies a dependency.
        Map<ResourceLocation, Integer> firstIndex = new HashMap<>();
        for (int i = size - 1; i >= 0; i--) {
            firstIndex.put(queue.get(i), i);
        }
        boolean[] emitted = new boolean[size];
        boolean[] onStack = new boolean[size];
        List<ResourceLocation> ordered = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            emitAfterPrerequisites(graph, queue, firstIndex, i, emitted, onStack, ordered);
        }
        if (ordered.size() != size || ordered.equals(queue)) {
            if (ordered.size() != size) {
                LOGGER.debug("research_lib: skipping queue normalization - {} entries in, {} out", size, ordered.size());
            }
            return false;
        }
        LOGGER.debug("research_lib: normalized research queue order {} -> {}", queue, ordered);
        queue.clear();
        queue.addAll(ordered);
        return true;
    }

    /** Recursive step of {@link #normalizeQueueOrder}; see its Javadoc for the two ordering rules
     * and the cycle guard. Operates on queue <b>indices</b> (§72) so repeated entries of one node
     * stay distinct entries. */
    private static void emitAfterPrerequisites(ResolvedResearchGraph graph, List<ResourceLocation> queue,
                                               Map<ResourceLocation, Integer> firstIndex, int index,
                                               boolean[] emitted, boolean[] onStack, List<ResourceLocation> out) {
        if (emitted[index] || onStack[index]) {
            return; // already placed, or reached again while being expanded (cycle guard)
        }
        onStack[index] = true;
        ResourceLocation nodeId = queue.get(index);
        // (1) §72: earlier levels of the same node come first, always.
        for (int j = 0; j < index; j++) {
            if (nodeId.equals(queue.get(j))) {
                emitAfterPrerequisites(graph, queue, firstIndex, j, emitted, onStack, out);
            }
        }
        // (2) the first queued entry of each prerequisite comes first (a prerequisite not in the
        // queue at all is ignored - it is already unlocked, or simply not queued; only the relative
        // order of queued entries is at stake here).
        for (ResourceLocation prereq : graph.prerequisitesOf(nodeId)) {
            Integer prereqIndex = firstIndex.get(prereq);
            if (prereqIndex != null && prereqIndex != index) {
                emitAfterPrerequisites(graph, queue, firstIndex, prereqIndex, emitted, onStack, out);
            }
        }
        onStack[index] = false;
        if (!emitted[index]) {
            emitted[index] = true;
            out.add(nodeId);
        }
    }

    /**
     * §81: how long the queue will be once {@code plan} (the still-missing prerequisite chain,
     * de-duplicated against the queue) and the target itself have been added.
     *
     * @param targetAlreadyCounted {@code true} when the target node already occupies an entry that
     *                             the operation re-uses rather than adding to (i.e. it is moved, not
     *                             appended), so it must not be counted twice
     */
    private static int projectedQueueSize(List<ResourceLocation> queue, List<ResourceLocation> plan,
                                          boolean targetAlreadyCounted) {
        int added = targetAlreadyCounted ? 0 : 1;
        for (ResourceLocation id : plan) {
            if (!queue.contains(id)) {
                added++;
            }
        }
        return queue.size() + added;
    }

    /** §72: multiset equality - same length and the same number of occurrences of every id. */
    private static boolean sameMultiset(List<ResourceLocation> a, List<ResourceLocation> b) {
        if (a.size() != b.size()) {
            return false;
        }
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        for (ResourceLocation id : a) {
            counts.merge(id, 1, Integer::sum);
        }
        for (ResourceLocation id : b) {
            Integer remaining = counts.get(id);
            if (remaining == null) {
                return false;
            }
            if (remaining == 1) {
                counts.remove(id);
            } else {
                counts.put(id, remaining - 1);
            }
        }
        return counts.isEmpty();
    }

    /**
     * §60: every still-missing prerequisite of {@code target}, transitively, ordered so that a node
     * always comes after the prerequisites it itself depends on (post-order DFS = deepest first).
     * {@code target} itself is not included - callers append it after this list.
     *
     * <p>Skipped entirely: nodes already unlocked, nodes whose tree is disabled (§13.4 - treated as
     * vacuously satisfied everywhere else too), and trigger nodes (§6.10: they can never enter the
     * queue; traversal still descends through them so <i>their</i> prerequisites are queued). The
     * {@code visited} set doubles as the cycle guard - {@link ResolvedResearchGraph} already excludes
     * cyclic nodes (§13.8), so this is belt-and-braces, but it also collapses the diamond case (a
     * prerequisite reachable by two paths is emitted once).</p>
     */
    public static List<ResourceLocation> collectMissingPrerequisiteChain(ServerLevel overworld, UUID scopeKey, ResourceLocation target) {
        ScopeProgress progress = get(overworld, scopeKey);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        List<ResourceLocation> ordered = new ArrayList<>();
        Set<ResourceLocation> visited = new HashSet<>();
        visited.add(target);
        for (ResourceLocation prereq : graph.prerequisitesOf(target)) {
            visitMissingPrerequisites(overworld, progress, graph, prereq, visited, ordered);
        }
        return ordered;
    }

    private static void visitMissingPrerequisites(ServerLevel overworld, ScopeProgress progress, ResolvedResearchGraph graph,
                                                  ResourceLocation nodeId, Set<ResourceLocation> visited, List<ResourceLocation> out) {
        if (!visited.add(nodeId)) {
            return; // already handled (diamond) or currently on the stack (cycle guard)
        }
        if (progress.unlockedNodes().contains(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return; // §13.4/§6.4: nothing to research here
        }
        for (ResourceLocation prereq : graph.prerequisitesOf(nodeId)) {
            visitMissingPrerequisites(overworld, progress, graph, prereq, visited, out);
        }
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null || graph.isExcluded(nodeId) || node.trigger().isPresent()) {
            return; // §6.10: a trigger node unlocks on its own and is never queueable
        }
        out.add(nodeId);
    }

    /**
     * Adds currency produced by the lab to the <b>node currently being researched</b>
     * (design doc §6.3, 2026-08-14再改訂; §60: that node is the queue's head), then auto-unlocks it
     * if its full cost is now met (§6.3), advancing the queue (§6.4) and firing unlock
     * effects/events.
     *
     * <p><b>2026-08-14再改訂</b>: this used to add {@code amount} into a scope-wide shared currency
     * pool and compare that pool's balance against the selected node's cost. That let progress
     * banked while node A was selected silently count toward node B too, whenever both required the
     * same currency - which contradicts Factorio's actual behavior (progress is tracked per
     * technology and never transfers between technologies, confirmed against the official wiki, see
     * design doc §6.3). Currency is now credited directly to the head node's own progress bucket
     * ({@link ScopeProgress#addNodeCurrency}), never to a shared pool.
     */
    public static void addCurrencyAndCheckUnlock(ServerLevel overworld, UUID scopeKey, ResourceLocation currency, long amount) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);

        Optional<ResourceLocation> selected = progress.activeNode();
        if (selected.isEmpty()) {
            return; // defensive: the lab gates production on a selection already being present
        }
        ResourceLocation nodeId = selected.get();
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || graph.isExcluded(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return;
        }
        // §60: the head may be a node the player deliberately dragged to the front before its
        // prerequisites were met - it must not progress (the lab/bench already refuse to consume
        // packs for it; this is the same gate one level deeper, so no other caller can bypass it).
        if (!prerequisitesMet(overworld, scopeKey, nodeId)) {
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
        popActiveAndAdvance(overworld, scopeKey, progress);
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node, 1);
    }

    /**
     * §74 (2026-09-28) - replaces §42's {@code addScienceCycleAndCheckUnlock}. Pumps {@code amount}
     * work (in {@link ResearchWork} units) into the <b>shared</b> pool of the node the scope is
     * currently researching, and unlocks it once the pool reaches that level's whole cost.
     *
     * <p><b>Why the caller passes the node and level it thinks it is working on.</b> Several
     * machines contribute within the same game tick, and the first one to finish the research
     * changes the queue head out from under the rest. Before §74 each machine re-read the active
     * node inside this method, so a contribution computed for node A could silently land on node B.
     * Now a contribution whose {@code nodeId}/{@code level} no longer match the scope's actual state
     * is rejected outright, which is also why the caller must not consume its science packs until
     * this method has told it how many cycle boundaries were really crossed.</p>
     *
     * <p><b>§75 (2026-09-28):</b> {@code freeWork} is work the caller has already earned without
     * paying for it - in practice one whole cycle cashed out of a machine's own productivity bank
     * (§74.1's Factorio productivity bar, moved into the block entity by §75 after the shared
     * version lit the bar on every lab in the scope). It is credited before the paid contribution,
     * and because it always arrives in whole cycles it leaves the paid contribution's position
     * inside the current cycle exactly where it was.</p>
     *
     * <p><b>§81 (2026-10-31) - the return value says how much was ABSORBED.</b> It used to be a bare
     * {@code int} of crossed cycle boundaries, and §75's prepayment made the caller debit its
     * internal buffer <em>before</em> this method ran. Every path that rejects or clamps a
     * contribution - another machine finished the research in the same tick, a prerequisite was
     * revoked with {@code /research revoke}, the tree was disabled, or simply
     * {@code granted = min(amount, total - before)} on the last cycle - therefore destroyed work the
     * machine had already paid science packs for, silently. The caller now learns exactly what the
     * pool took and refunds the difference to its own buffer. See {@link WorkResult}.</p>
     *
     * @return what the pool absorbed and how many cycle boundaries that crossed; never {@code null}.
     *         A {@link WorkResult#NONE} means the contribution was rejected outright (stale
     *         node/level, missing node, disabled tree, unmet prerequisites), so the caller keeps all
     *         of it. Cycles granted by productivity are deliberately never counted in
     *         {@link WorkResult#boundariesCrossed()} - they are the free ones.
     */
    public static WorkResult contributeScienceWork(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId,
                                            int level, long amount, long freeWork) {
        if (nodeId == null || (amount <= 0 && freeWork <= 0)) {
            return WorkResult.NONE;
        }
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);

        Optional<ResourceLocation> selected = progress.activeNode();
        if (selected.isEmpty() || !nodeId.equals(selected.get())) {
            return WorkResult.NONE; // §74: the queue head moved on (very likely another machine just finished it)
        }
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        if (node == null || node.scienceCost().isEmpty() || graph.isExcluded(nodeId) || !ResearchTreeState.isNodeTreeEnabled(overworld, nodeId)) {
            return WorkResult.NONE;
        }
        if (!prerequisitesMet(overworld, scopeKey, nodeId)) {
            return WorkResult.NONE; // §60, see addCurrencyAndCheckUnlock
        }
        // §71 (F-7): everything below is scoped to the level being researched right now. A caller
        // that computed its contribution against the previous level (a level-up happened earlier in
        // this same tick) is rejected rather than credited at the wrong cycle length.
        int currentLevel = progress.getCompletedLevels(nodeId) + 1;
        if (level != currentLevel) {
            return WorkResult.NONE;
        }

        int ticksPerUnit = node.effectiveProcessingTicks(currentLevel);
        long unit = ResearchWork.unitWork(ticksPerUnit);
        long total = ResearchWork.totalWork(ticksPerUnit, node.effectiveTimes(currentLevel));
        long before = progress.getScienceWork(nodeId);

        // §75: free (productivity) work first - see the method doc.
        long freeGranted = 0L;
        if (freeWork > 0 && before < total) {
            freeGranted = Math.max(0L, Math.min(freeWork, total - before));
            if (freeGranted > 0) {
                progress.addScienceWork(nodeId, freeGranted);
                before += freeGranted;
            }
        }

        long granted = Math.max(0L, Math.min(amount, total - before));
        int crossed = granted > 0 ? ResearchWork.boundariesCrossed(before, granted, ticksPerUnit) : 0;
        if (granted > 0) {
            progress.addScienceWork(nodeId, granted);
        }
        data.markDirty();
        WorkResult result = new WorkResult(crossed, granted, freeGranted);

        if (before + granted < total) {
            // A non-zero `crossed` means packs were consumed and the shared bar jumped a notch, so
            // the caller pushes an authoritative snapshot. Between boundaries the bar is carried by
            // ResearchEtaPacket's interpolation instead (§74), which is why this path stays exactly
            // as chatty as the pre-§74 "one sync per completed cycle" was.
            return result;
        }

        boolean levelled = node.isLevelled();
        int completedLevels = levelled ? progress.addCompletedLevel(nodeId) : 1;
        boolean hasNextLevel = node.hasLevelAfter(completedLevels);

        // §71: the within-level cycle counter always resets; the completed-level count must NOT be
        // wiped, which is why a levelled node uses clearCycleProgress here and only a plain one goes
        // through clearNodeProgress (that method also drops the level count - deliberately, since its
        // other callers are grant/revoke/reset, which do mean "forget this node entirely").
        if (levelled) {
            progress.clearCycleProgress(nodeId);
        } else {
            progress.clearNodeProgress(nodeId);
        }
        progress.unlockedNodes().add(nodeId);

        // §72 (2026-09-10) - REVERSES §71's queue policy. §71 kept a levelled node pinned at the
        // head and rolled straight into its next level; the user pointed out that is not what
        // Factorio does. There, only the level just researched leaves the queue, and a further level
        // is something you QUEUE AGAIN - adding the same technology once more simply stacks up as
        // "the next level". So a finished level now always pops, exactly like an ordinary node, and
        // the queue's next entry becomes the research in progress.
        //
        // The one carve-out is the 🔁 toggle (also §72, and the reason `hasNextLevel` still matters):
        // for an INFINITE research the player can ask for the node to be appended back to the
        // queue's TAIL on completion - behind everything else already queued, never pinned in front
        // of it. Anything finite is deliberately excluded: it has an end, and Factorio's own repeat
        // affordance exists precisely because an infinite one does not.
        boolean repeat = levelled && hasNextLevel && node.levels().get().infinite() && progress.isRepeat(nodeId);
        popActiveAndAdvance(overworld, scopeKey, progress, repeat ? nodeId : null);
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node, levelled ? completedLevels : 1);
        return result;
    }

    /**
     * §81: what {@link #contributeScienceWork} actually took, so a §75 prepaying machine can refund
     * the rest to its own buffer instead of losing it.
     *
     * @param boundariesCrossed cycle boundaries the paid contribution crossed (§74's old return value)
     * @param absorbedWork      how much of {@code amount} the shared pool took (0 .. amount)
     * @param absorbedFreeWork  how much of {@code freeWork} the shared pool took (0 .. freeWork)
     */
    public record WorkResult(int boundariesCrossed, long absorbedWork, long absorbedFreeWork) {

        /** Nothing was absorbed - the caller keeps every bit of what it offered. */
        public static final WorkResult NONE = new WorkResult(0, 0L, 0L);
    }

    /**
     * §71: may {@code nodeId} be selected / queued right now? Before F-7 this was simply "not
     * already unlocked" (spelled out inline in {@code SelectNodePacket}/{@code EnqueueNodePacket});
     * a levelled node breaks that equivalence, because it becomes "unlocked" the moment its first
     * level completes and yet is still very much researchable. Both packets now ask here, so the two
     * entry points cannot drift apart.
     */
    public static boolean isResearchable(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchNode node = ResearchDataManager.nodes().get(nodeId);
        if (node == null) {
            return false;
        }
        if (!isUnlocked(overworld, scopeKey, nodeId)) {
            return true;
        }
        return node.hasLevelAfter(get(overworld, scopeKey).getCompletedLevels(nodeId));
    }

    /**
     * §71: the level of {@code nodeId} currently being researched for {@code scopeKey} - completed
     * levels + 1. Always {@code 1} for a node that has never been worked on, and for every
     * non-levelled node (which has exactly one level and is simply "unlocked" once it is done).
     */
    public static int activeLevel(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        return get(overworld, scopeKey).getCompletedLevels(nodeId) + 1;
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

        applyUnlockEffects(overworld, scopeKey, nodeId, node, 1);
        return true;
    }

    /**
     * §15.2 admin {@code /research grant}: force-unlocks {@code nodeId} for {@code scopeKey}
     * without consuming any currency cost. No-op (returns {@code false}) if the node doesn't
     * exist, is cycle-excluded (§13.8), belongs to a currently-disabled tree (§13.4), or is
     * already unlocked. Clears any partial progress on the node and removes it from the queue -
     * which, when it was the queue's head, is exactly the "advance to the next research" step the
     * normal unlock path ({@link #addCurrencyAndCheckUnlock}) performs - then fires the same
     * {@code unlocks} effects and {@link ResearchNodeUnlockedEvent} a normal unlock would, so
     * downstream side effects (item grants, {@code locks}/{@code reveals} gating via
     * {@code core.lock}, vanilla recipe-book sync) apply exactly as they would through ordinary play.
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
        // §71: granting a levelled node completes it as far as it can be completed - every level of
        // a finite progression, or just level 1 of an infinite one (which by definition can never be
        // "granted" to the end). Without this the node would count as unlocked at level 0, i.e. its
        // level-scaled effects would apply nothing at all.
        int grantedLevel = 1;
        if (node.isLevelled()) {
            grantedLevel = node.levels().get().infinite() ? 1 : node.levels().get().maxLevel();
            progress.setCompletedLevels(nodeId, grantedLevel);
        }
        progress.unlockedNodes().add(nodeId);
        ResourceLocation oldHead = progress.activeNode().orElse(null);
        // §72: a granted node is finished as far as it can be, so EVERY entry of it leaves the queue
        // (before §72 there could only ever be one). Dangling heads are dropped afterwards for the
        // same reason popActiveAndAdvance does it - the head must never reference a deleted node.
        if (progress.queue().removeIf(nodeId::equals)) {
            while (!progress.queue().isEmpty() && !ResearchDataManager.nodes().containsKey(progress.queue().get(0))) {
                progress.queue().remove(0);
            }
            postQueueChange(overworld, scopeKey, progress, oldHead);
        }
        data.markDirty();

        applyUnlockEffects(overworld, scopeKey, nodeId, node, grantedLevel);
        return true;
    }

    /**
     * §15.2 admin {@code /research revoke} (and, since §63, the creative-only "再ロック" button via
     * {@code CreativeRelockNodePacket}): removes {@code nodeId} from {@code scopeKey}'s unlocked set.
     * Deliberately does <b>not</b> roll back {@code unlocks} effects (item grants, fired events,
     * etc.) - reversing those isn't generally well-defined - so this only makes future gate checks
     * (recipe/element/action locks, prerequisite checks) treat the node as locked again; it is not a
     * full undo. No-op (returns {@code false}) if the node wasn't unlocked in the first place.
     *
     * <p><b>§63 additions.</b> Two things the original three-line implementation left undone:</p>
     * <ul>
     *   <li>{@link ScopeProgress#clearNodeProgress} is now called, mirroring {@link #adminGrant}'s
     *       own {@code clearNodeProgress} call. Leaving a fully-paid-off node's currency/science
     *       cycles behind would make a relocked node re-complete the instant anything ticked it, so
     *       "locked again" would not have survived contact with the research lab. Clearing it means
     *       the node can genuinely be researched again from zero, which is exactly what this is used
     *       for during testing.</li>
     *   <li>{@link ResearchNodeRevokedEvent} is posted, the counterpart of the
     *       {@link ResearchNodeUnlockedEvent} {@link #applyUnlockEffects} posts. Without it nothing
     *       re-ran {@code VanillaRecipeLockSync}, and §52.5's push-state recipe book kept every
     *       recipe the node had granted until the player next logged in - i.e. the revoke had no
     *       visible effect on crafting at all. See that event's Javadoc.</li>
     * </ul>
     * Only this one node is affected: nodes downstream of it stay unlocked (§15.2's "not an undo"),
     * which is consistent for gating because every lock kind resolves as an OR across the nodes that
     * reveal it, so a recipe another unlocked node also reveals correctly stays available.
     */
    public static boolean adminRevoke(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        ScopeProgress progress = data.getOrCreate(scopeKey);
        if (!progress.unlockedNodes().remove(nodeId)) {
            return false;
        }
        progress.clearNodeProgress(nodeId);
        data.markDirty();
        MinecraftForge.EVENT_BUS.post(new ResearchNodeRevokedEvent(overworld, scopeKey, nodeId));
        syncScope(overworld, scopeKey); // §81: a relock is a progress change like any other
        return true;
    }

    /**
     * §15.2 admin {@code /research reset}: wipes every field of {@code scopeKey}'s progress
     * (unlocked nodes, per-node currency progress, the queue and with it whatever was being
     * researched) back to a fresh scope's state. Irreversible by design (§15.2 決定: 確認なしで即実行、
     * 取り消し操作は無し) - the caller (the command) is responsible for warning the operator.
     */
    public static void adminReset(ServerLevel overworld, UUID scopeKey) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        data.getOrCreate(scopeKey).resetAll();
        data.markDirty();
        syncScope(overworld, scopeKey); // §81
    }

    /**
     * §81: discards the scope's orphan NBT entries - the progress/queue/level entries kept for
     * node ids that are not in the currently loaded data (see {@link ScopeProgress#clearOrphans()}).
     * Exposed for an admin command; nothing in the load/save path ever calls it, which is the whole
     * point of the orphan mechanism.
     *
     * @return how many entries were discarded
     */
    public static int clearOrphans(ServerLevel overworld, UUID scopeKey) {
        ResearchProgressSavedData data = ResearchProgressSavedData.get(overworld);
        int cleared = data.getOrCreate(scopeKey).clearOrphans();
        if (cleared > 0) {
            data.markDirty();
        }
        return cleared;
    }

    /**
     * §60: pops the just-unlocked head off the queue, then discards any further head that references
     * a node ID no longer present in the registry (design doc §6.11: a datapack update deleted that
     * node - silently skip it rather than leaving it as the research target; no logging, this is the
     * expected/unremarkable case per §6.11). Whatever ends up at the front is the new research
     * target, so this fires the same {@link ResearchQueueChangedEvent} +
     * {@link ResearchNodeSelectedEvent} pair every other queue mutation does.
     */
    private static void popActiveAndAdvance(ServerLevel overworld, UUID scopeKey, ScopeProgress progress) {
        popActiveAndAdvance(overworld, scopeKey, progress, null);
    }

    /**
     * §72: as above, and - when {@code repeatId} is non-null - appends one fresh entry for that node
     * to the queue's <b>tail</b> in the same mutation, so the 🔁 toggle produces exactly one
     * {@link ResearchQueueChangedEvent} rather than a pop event followed by an enqueue event. The
     * per-node and whole-queue caps are re-checked here too: the toggle must not be a way around
     * {@link ScopeProgress#MAX_QUEUE_OCCURRENCES} for a player who leaves it on overnight.
     */
    private static void popActiveAndAdvance(ServerLevel overworld, UUID scopeKey, ScopeProgress progress,
                                            ResourceLocation repeatId) {
        ResourceLocation oldHead = progress.activeNode().orElse(null);
        List<ResourceLocation> queue = progress.queue();
        if (!queue.isEmpty()) {
            queue.remove(0);
        }
        while (!queue.isEmpty() && !ResearchDataManager.nodes().containsKey(queue.get(0))) {
            queue.remove(0);
        }
        if (repeatId != null) {
            ResearchNode repeatNode = ResearchDataManager.nodes().get(repeatId);
            if (repeatNode != null && queue.size() < ScopeProgress.MAX_QUEUE_SIZE
                    && progress.countInQueue(repeatId)
                        < ScopeProgress.queueOccurrenceLimit(repeatNode, progress.getCompletedLevels(repeatId))) {
                queue.add(repeatId);
            } else {
                LOGGER.debug("research_lib: repeat re-queue of {} skipped - queue cap reached", repeatId);
            }
        }
        postQueueChange(overworld, scopeKey, progress, oldHead);
    }

    /**
     * §60: single place the two queue-related events are raised from. {@link ResearchQueueChangedEvent}
     * always fires (callers only reach here after an actual mutation); {@link ResearchNodeSelectedEvent}
     * fires only when the head - i.e. the node being researched - actually became a different,
     * non-null node, preserving that event's documented "which node is now selected, never cleared
     * to none" contract.
     */
    private static void postQueueChange(ServerLevel overworld, UUID scopeKey, ScopeProgress progress, ResourceLocation oldHead) {
        MinecraftForge.EVENT_BUS.post(new ResearchQueueChangedEvent(overworld, scopeKey, progress.queue()));
        ResourceLocation newHead = progress.activeNode().orElse(null);
        if (newHead != null && !newHead.equals(oldHead)) {
            MinecraftForge.EVENT_BUS.post(new ResearchNodeSelectedEvent(overworld, scopeKey, newHead));
        }
        // §81 (2026-10-31, 実機「研究が完了してもHUD・機械GUIが古い研究を表示し続ける」): the queue
        // snapshot every client draws from is pushed HERE, by the store, instead of being each
        // caller's responsibility.
        //
        // Before §81 the only thing that broadcast a completion was the block entity's
        // `if (crossed > 0) syncToScope(..)`, i.e. the return value of contributeScienceWork - and
        // that return value is deliberately 0 whenever the level was finished by PRODUCTIVITY work
        // (freeWork brings `before` up to `total`, so `granted` clamps to 0 and no cycle boundary is
        // reported). The research then unlocked, the queue popped and nothing at all was sent: the
        // HUD, the lab GUI and the bench GUI all kept drawing the finished research from their last
        // snapshot until the player reopened the tree screen and a RequestSyncPacket went out.
        // Every queue mutation reaches this method, so putting the sync here covers completion,
        // level-up, "the queue is now empty" and "the head changed" in one place.
        syncScope(overworld, scopeKey);
    }

    /**
     * §81: one place the store pushes an authoritative {@code SyncProgressPacket} from. Redundant
     * calls are cheap - {@link NetworkHandler#syncToScope} skips a player whose last snapshot was
     * byte-identical - so every mutation path may call it without first working out whether some
     * other path in the same tick already did.
     */
    private static void syncScope(ServerLevel overworld, UUID scopeKey) {
        NetworkHandler.syncToScope(overworld, scopeKey);
    }

    /**
     * §71: {@code nodeLevel} is the level just reached (1 for every non-levelled node, and for the
     * first level of a levelled one). Effects are told the level via
     * {@link ResearchUnlockEffect#applyAtLevel}, whose default implementation runs the pre-§71
     * {@code apply} once, at level 1 only - so a third-party effect written before F-7 keeps its
     * exact old semantics on a levelled node instead of firing again on every level-up.
     *
     * <p>{@link ResearchNodeUnlockedEvent} is posted on <em>every</em> level, not only the first.
     * Its subscribers are the recipe-book convergence (§52.5, idempotent by construction) and the
     * unlock toast (§15.3) - and a levelled research reaching level 4 is precisely the moment the
     * player wants to be told about, which is the same reason Factorio announces each level of an
     * infinite technology rather than only its first.</p>
     */
    private static void applyUnlockEffects(ServerLevel overworld, UUID scopeKey, ResourceLocation nodeId, ResearchNode node, int nodeLevel) {
        for (ResearchUnlockEffect effect : node.unlocks()) {
            effect.applyAtLevel(overworld, scopeKey, nodeId, nodeLevel);
        }
        MinecraftForge.EVENT_BUS.post(new ResearchNodeUnlockedEvent(overworld, scopeKey, nodeId));
        // §81: every unlock ends with a fresh snapshot, including the paths that never touch the
        // queue (a trigger node, {@code /research grant} on a node that was not queued). Run after
        // the effects so an effect that itself changes progress is included rather than overwritten.
        syncScope(overworld, scopeKey);
    }

    private ResearchProgressStore() {
    }
}
