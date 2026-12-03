package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.core.progress.ResearchWork;
import com.yuhhamu.researchlib.network.SyncProgressPacket;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client-side cache of the last {@code SyncProgressPacket} received (design doc §6.9).
 *
 * <p><b>2026-08-14再改訂</b>: tracks progress per node (matching Factorio's per-technology progress
 * retention, §6.3) rather than a single scope-wide currency pool.
 */
public final class ClientResearchProgress {

    private static volatile Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = Map.of();
    /** §74: nodeId -> the scope's shared accumulated work ({@code ResearchWork} units). The
     * authoritative baseline; {@link ClientResearchEta} carries the bar forward between snapshots. */
    private static volatile Map<ResourceLocation, Long> scienceWork = Map.of();
    /** §71 (F-7): nodeId -> completed level count for levelled/infinite nodes. */
    private static volatile Map<ResourceLocation, Integer> nodeLevels = Map.of();
    private static volatile Set<ResourceLocation> unlockedNodes = Set.of();
    /** §72: infinite nodes whose "re-queue on completion" toggle is on. */
    private static volatile Set<ResourceLocation> repeatNodes = Set.of();
    /** §60: the research queue, front-to-back; its head is the node currently being researched.
     * §72: a MULTISET - the same levelled node may appear several times, one entry per queued
     * level (see {@link #queueLevelAt(int)}). */
    private static volatile List<ResourceLocation> queue = List.of();
    /**
     * §81: monotonically increasing "which progress snapshot is this" counter, bumped once per
     * {@link #apply}. The tree screen caches a few per-node, per-level display objects (the card
     * badge list in particular) that are derived from the completed-level count, so they have to be
     * thrown away whenever a new {@code SyncProgressPacket} could have changed the level - which is
     * exactly what this counter lets a cache notice cheaply.
     */
    private static volatile int generation;

    public static void apply(SyncProgressPacket packet) {
        nodeProgress = packet.nodeProgress();
        scienceWork = packet.scienceWork();
        // §74: an authoritative snapshot supersedes whatever the ETA packet was interpolating from -
        // in particular right after a level completes, where the last estimate still describes the
        // level that just ended and would otherwise keep the bar full for up to half a second.
        ClientResearchEta.invalidateWorkBaseline();
        nodeLevels = packet.nodeLevels();
        unlockedNodes = packet.unlockedNodes();
        repeatNodes = packet.repeatNodes();
        queue = packet.queue();
        // §81: bumped LAST, so a cache keyed on it never sees a new generation against old data.
        generation++;
    }

    /** §81: see {@link #generation} - the current progress generation, for cache invalidation. */
    public static int generation() {
        return generation;
    }

    /**
     * §81: drops everything back to the pre-login empty state, called from the
     * {@code ClientPlayerNetworkEvent.LoggingOut} handler. Without it the previous world's unlocked
     * set and queue - {@code static} fields on a client-side singleton - stayed live after
     * disconnecting, so the next world (or a single-player world opened right after) briefly showed
     * the old save's research as already unlocked until its first sync arrived.
     */
    public static void reset() {
        nodeProgress = Map.of();
        scienceWork = Map.of();
        nodeLevels = Map.of();
        unlockedNodes = Set.of();
        repeatNodes = Set.of();
        queue = List.of();
        generation++;
        ClientResearchEta.invalidateWorkBaseline();
    }

    /** §72: is {@code nodeId} marked to be appended back to the queue when its level completes? */
    public static boolean isRepeat(ResourceLocation nodeId) {
        return repeatNodes.contains(nodeId);
    }

    /** §72: how many entries of {@code nodeId} the queue currently holds. */
    public static int queueCount(ResourceLocation nodeId) {
        int count = 0;
        for (ResourceLocation id : queue) {
            if (id.equals(nodeId)) {
                count++;
            }
        }
        return count;
    }

    /**
     * §72: the <b>level</b> the queue entry at {@code index} stands for - "completed levels + the
     * number of earlier entries of the same node + 1". The mirror of
     * {@code ScopeProgress#queueLevelAt}, and the number every queue-card badge, tooltip and cost
     * line uses, so a node queued three times reads Lv1 / Lv2 / Lv3 left to right rather than three
     * identical cards. The head entry therefore always agrees with {@link #currentLevel} (no earlier
     * occurrence can exist in front of it).
     */
    public static int queueLevelAt(int index) {
        List<ResourceLocation> current = queue;
        if (index < 0 || index >= current.size()) {
            return 1;
        }
        ResourceLocation id = current.get(index);
        int before = 0;
        for (int i = 0; i < index; i++) {
            if (current.get(i).equals(id)) {
                before++;
            }
        }
        return getCompletedLevels(id) + before + 1;
    }

    /** {@code nodeId}'s own accumulated progress for {@code currency} (0 if never contributed to, §6.3). */
    public static long getNodeCurrency(ResourceLocation nodeId, ResourceLocation currency) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.get(nodeId);
        return perCurrency == null ? 0L : perCurrency.getOrDefault(currency, 0L);
    }

    /** §74: {@code nodeId}'s last authoritative shared work total ({@code ResearchWork} units). */
    public static long getScienceWork(ResourceLocation nodeId) {
        return scienceWork.getOrDefault(nodeId, 0L);
    }

    /**
     * §74: {@code node}'s shared work <b>as it should be drawn right now</b> - the last authoritative
     * snapshot, carried forward at the rate {@link ClientResearchEta} last reported for the scope.
     * Without this the bar would only move when a cycle boundary is crossed (once every several
     * seconds), which is precisely the jerkiness the pre-§74 per-machine bar had.
     */
    public static double smoothScienceWork(TreeSyncPacket.NodeEntry node) {
        long authoritative = getScienceWork(node.id());
        return ClientResearchEta.smoothWork(node.id(), authoritative, totalWork(node));
    }

    /** §74: the whole work cost of the level of {@code node} currently being researched. */
    public static long totalWork(TreeSyncPacket.NodeEntry node) {
        return ResearchWork.totalWork(currentProcessingTicks(node), currentTimes(node));
    }

    /** §74: how many full cycles of the current level are done - what {@code scienceCycles} used to
     * hold directly, now derived from the shared work pool. */
    public static int getScienceCycles(TreeSyncPacket.NodeEntry node) {
        return ResearchWork.cycles(getScienceWork(node.id()), currentProcessingTicks(node));
    }

    /** §74: how far into the current cycle the <b>shared</b> pool is, 0..1 - identical on every
     * machine, which is what makes Factorio's per-pack-slot bar meaningful with several labs. */
    public static double unitFraction(TreeSyncPacket.NodeEntry node) {
        long unit = ResearchWork.unitWork(currentProcessingTicks(node));
        double work = smoothScienceWork(node);
        return (work % unit) / (double) unit;
    }

    public static boolean isUnlocked(ResourceLocation nodeId) {
        return unlockedNodes.contains(nodeId);
    }

    /** §71 (F-7): how many levels of {@code nodeId} are finished (0 for an untouched node). */
    public static int getCompletedLevels(ResourceLocation nodeId) {
        return nodeLevels.getOrDefault(nodeId, 0);
    }

    /**
     * §71 (F-7): the level of {@code node} currently being researched - completed + 1, clamped to a
     * finite progression's maximum so a fully finished 3-level node reads "3 / 3" rather than
     * "4 / 3". Always {@code 1} for a node without {@code levels}.
     */
    public static int currentLevel(TreeSyncPacket.NodeEntry node) {
        if (node.levels().isEmpty()) {
            return 1;
        }
        var levels = node.levels().get();
        int next = getCompletedLevels(node.id()) + 1;
        return levels.infinite() ? next : Math.min(next, levels.maxLevel());
    }

    /** §71: true when {@code node} still has a level left to research (always true while infinite). */
    public static boolean hasRemainingLevel(TreeSyncPacket.NodeEntry node) {
        if (node.levels().isEmpty()) {
            return !isUnlocked(node.id());
        }
        var levels = node.levels().get();
        return levels.infinite() || getCompletedLevels(node.id()) < levels.maxLevel();
    }

    /**
     * §71: {@code node}'s {@code science_pack_cost.times} for the level currently being researched.
     * The scaling itself is {@code ResearchLevels}' - the very same class and the very same maths the
     * server uses to decide when a level completes - so the number on screen cannot drift from the
     * number being enforced.
     */
    public static int currentTimes(TreeSyncPacket.NodeEntry node) {
        return timesAtLevel(node, currentLevel(node));
    }

    /** §72: {@code node}'s scaled {@code times} for an arbitrary level - what a queue card that is
     * not the head needs, since its entry stands for a later level than the one in progress. */
    public static int timesAtLevel(TreeSyncPacket.NodeEntry node, int level) {
        if (node.scienceCost().isEmpty()) {
            return 0;
        }
        int base = node.scienceCost().get().times();
        return node.levels().map(l -> l.scaleTimes(base, level)).orElse(base);
    }

    /** §71: {@code node}'s {@code science_pack_cost.processing_ticks} for the level being researched. */
    public static int currentProcessingTicks(TreeSyncPacket.NodeEntry node) {
        return processingTicksAtLevel(node, currentLevel(node));
    }

    /** §72: {@code node}'s scaled {@code processing_ticks} for an arbitrary level. */
    public static int processingTicksAtLevel(TreeSyncPacket.NodeEntry node, int level) {
        if (node.scienceCost().isEmpty()) {
            return 0;
        }
        int base = node.scienceCost().get().processingTicks();
        return node.levels().map(l -> l.scaleProcessingTicks(base, level)).orElse(base);
    }

    /**
     * §60 (2026-09-08): the node currently being researched, or {@code null} when nothing is. Kept
     * under the old name so every existing caller (the lab/bench screens, the tree screen's state
     * colouring) keeps reading "what is being researched" through one accessor - it is simply
     * derived from the queue's head now instead of from its own synced field, mirroring
     * {@code ScopeProgress#activeNode()} server-side.
     */
    public static ResourceLocation selectedNode() {
        List<ResourceLocation> current = queue;
        return current.isEmpty() ? null : current.get(0);
    }

    /**
     * §60: true when {@code nodeId}'s own prerequisites are not all unlocked yet - the client-side
     * counterpart of {@code ResearchProgressStore#prerequisitesMet}, used to grey out queue cards
     * and to explain why a queued node isn't progressing. Reads the server-resolved prerequisite
     * list off {@link ClientResearchTreeData} (already soft-dependency/cycle filtered by
     * {@code ResolvedResearchGraph} before it was synced, §13.2/§13.8), so no client-side judgement
     * beyond "is each of these unlocked" happens here. An id with no synced node entry (stale data)
     * counts as "met" so nothing is greyed out on a guess.
     */
    public static boolean prerequisitesUnmet(ResourceLocation nodeId) {
        var node = ClientResearchTreeData.node(nodeId);
        return node != null && !node.prerequisites().stream().allMatch(ClientResearchProgress::isUnlocked);
    }

    /** §68 (F-1): true when {@code nodeId} is somewhere in the research queue. */
    public static boolean isQueued(ResourceLocation nodeId) {
        return queue.contains(nodeId);
    }

    /**
     * §68 (F-1, Factorio parity): true when {@code nodeId} is not researchable right now, but
     * <b>would</b> become researchable once the nodes already in the queue finish - Factorio paints
     * exactly these "addable" technologies orange, so that a greyed-out node reliably means
     * "blocked by something you have not queued" instead of the current single grey lump that
     * covers both cases.
     *
     * <p>Judged entirely client-side from data already synced: each node's server-resolved
     * {@code prerequisites} ({@link ClientResearchTreeData}, already soft-dependency/cycle filtered
     * by {@code ResolvedResearchGraph}, §13.2/§13.8), the unlocked set, and the queue. Walks the
     * prerequisite closure transitively - a node two links behind a queued one is just as much
     * "waiting" as its direct dependent - and carries a {@code visited} set so a malformed cycle
     * that somehow survived server-side filtering cannot spin here (same defence §60.3's auto-queue
     * walk uses).</p>
     *
     * <p>A prerequisite that is neither unlocked nor queued (in particular an un-fired trigger node,
     * which §6.10 forbids queueing at all) makes the whole chain fail, i.e. the node stays plain
     * LOCKED - correctly, since nothing currently in the queue will ever unblock it.</p>
     */
    public static boolean waitingOnQueue(ResourceLocation nodeId) {
        var node = ClientResearchTreeData.node(nodeId);
        if (node == null || isUnlocked(nodeId)) {
            return false;
        }
        Set<ResourceLocation> visited = new HashSet<>();
        for (ResourceLocation prerequisite : node.prerequisites()) {
            if (!unlockedOrQueuedChain(prerequisite, visited)) {
                return false;
            }
        }
        return true;
    }

    /** @see #waitingOnQueue - the recursive half: is {@code id} either already unlocked, or queued
     * with every one of its own prerequisites likewise unlocked-or-queued? */
    private static boolean unlockedOrQueuedChain(ResourceLocation id, Set<ResourceLocation> visited) {
        if (isUnlocked(id)) {
            return true;
        }
        if (!visited.add(id)) {
            // Already being examined further up this recursion: treat as satisfied so a cycle can
            // only ever make the answer "waiting", never an infinite descent.
            return true;
        }
        if (!isQueued(id)) {
            return false;
        }
        var node = ClientResearchTreeData.node(id);
        if (node == null) {
            return false;
        }
        for (ResourceLocation prerequisite : node.prerequisites()) {
            if (!unlockedOrQueuedChain(prerequisite, visited)) {
                return false;
            }
        }
        return true;
    }

    /**
     * §69 (F-3): how far {@code node} has got through its own cost, 0..1 - the single source of
     * truth behind both the tree screen's §68 (F-8) progress ring and the HUD's progress bar, so the
     * two can never show a different fraction for the same node. Handles both cost models: the §42
     * cycle count for a {@code science_pack_cost} node, and the minimum per-currency completion
     * ratio for a legacy {@code cost} node. A node with neither (a trigger node, or a costless one)
     * is 0.
     *
     * <p>Note this is the raw "how much work is banked" figure; the caller decides whether to show
     * it at all (the ring, for instance, suppresses it for unlocked nodes - see
     * {@code ResearchTreeScreen#retainedProgressRatio}).</p>
     */
    public static double progressRatio(TreeSyncPacket.NodeEntry node) {
        if (node.scienceCost().isPresent()) {
            // §71 (F-7): the denominator is the CURRENT LEVEL's cycle count, so the ring/HUD bar
            // show progress through the level being researched rather than through level 1 forever.
            long total = totalWork(node);
            return total <= 0 ? 0 : Math.min(1.0, smoothScienceWork(node) / (double) total);
        }
        if (node.cost().isEmpty()) {
            return 0;
        }
        return node.cost().stream()
                .mapToDouble(c -> c.amount() <= 0 ? 1.0
                        : Math.min(1.0, getNodeCurrency(node.id(), c.currency()) / (double) c.amount()))
                .min().orElse(0);
    }

    public static List<ResourceLocation> queue() {
        return queue;
    }

    private ClientResearchProgress() {
    }
}
