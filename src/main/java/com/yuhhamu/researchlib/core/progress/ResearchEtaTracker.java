package com.yuhhamu.researchlib.core.progress;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.network.ResearchEtaPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * §69 (F-4): server-side estimator for "how long until the current research finishes".
 *
 * <p>ResearchLib can be far more precise about this than Factorio's own ETA is, because a
 * {@code science_pack_cost} node's total work is an exact, deterministic number of cycles
 * ({@code times}) of an exact length ({@code processing_ticks}, §42), and the speed-module-corrected
 * cycle length ({@code scienceCycleEffectiveTicks}, §53) is already computed server-side every tick.
 * The only genuinely unknown quantity is <b>how many machines are actually working on it right
 * now</b> - which is what this class collects.</p>
 *
 * <h3>How machines are counted</h3>
 * <p>Every research lab / research bench that is in science-cycle mode for the scope's active node
 * calls {@link #report} once per tick with its own effective cycle length and whether it is actually
 * able to advance this tick (all required packs present <em>and</em> powered). Reports older than
 * {@link #STALE_TICKS} are discarded, so a lab that stops ticking (chunk unloaded, block broken,
 * queue head switched) drops out of the estimate on its own without any teardown hook - the same
 * "state is re-derived, never bookkept" approach the rest of the progress code uses.</p>
 *
 * <h3>The estimate itself</h3>
 * <p>Each <em>supplied</em> machine contributes {@code 1 / effectiveTicks} cycles per tick; the
 * combined rate divides the remaining cycle count. Machines that are present but <b>not</b> supplied
 * are counted separately and deliberately excluded from the rate: including them would produce the
 * worst possible failure mode for this feature, an ETA that keeps counting down on a lab that ran
 * out of science packs an hour ago. When no machine is supplied the estimate is reported as
 * {@link ResearchEtaPacket#UNKNOWN_ETA} and the client shows a state ("no lab running") instead of
 * a time - the design brief's explicit requirement.</p>
 *
 * <p>Deliberate simplifications, all of which err on the side of over-estimating the time left:
 * the in-flight partial cycle of each machine is ignored (worth under one cycle across the whole
 * estimate, while the display granularity is minutes); the research bench's QTE speed boost
 * (§6.12, 1.5x while the player hits the timing window) is not modelled, since it depends on a
 * human continuing to play the minigame; and productivity modules are not modelled because §42
 * deliberately does not apply them to the cycle model at all.</p>
 */
public final class ResearchEtaTracker {

    /** A report older than this many ticks no longer counts - see the class Javadoc. Comfortably
     * longer than {@link #SYNC_INTERVAL_TICKS} so a machine reporting every tick is never dropped
     * between two aggregation passes. */
    private static final int STALE_TICKS = 60;

    /** How often the aggregate is recomputed and pushed to clients. §69 used 40 ticks (2 seconds),
     * which was right while this packet only carried a minute-granular ETA. §74 also puts the shared
     * work pool and its fill rate on it, and that pair is what every progress bar interpolates from,
     * so the refresh has to be short enough that a lost or reordered packet cannot leave a bar
     * visibly running ahead of reality. Half a second costs four small packets per second per player
     * in an actively researching scope - and exactly zero when nothing is progressing, since the
     * snapshot is only sent when it differs from the last one that player received. */
    private static final int SYNC_INTERVAL_TICKS = 10;

    /** One machine's latest report. {@code supplied} means "advanced, or would have advanced, this
     * tick" - i.e. every required pack was present and the lab had the power for it. */
    private record MachineReport(ResourceLocation nodeId, int effectiveTicks, boolean supplied,
                                 double productivityBonus, long inFlightWork, long lastSeenTick) {
    }

    /** Identity of a reporting machine: dimension + position, so two labs in different dimensions
     * at the same coordinates are two machines. */
    private record MachineKey(ResourceLocation dimension, BlockPos pos) {
    }

    private static final Map<UUID, Map<MachineKey, MachineReport>> REPORTS = new HashMap<>();

    /** Last snapshot actually sent to each online player, so an unchanged snapshot costs no packet
     * (in particular the very common "nothing queued" and "nothing running" cases send nothing at
     * all after the first time). Keyed per player rather than per scope so that a player joining -
     * or moving between scopes - always gets a fresh push. */
    private static final Map<UUID, ResearchEtaPacket> LAST_SENT = new HashMap<>();

    /**
     * Called every tick by a lab/bench that is processing {@code nodeId} in §42 cycle mode.
     * Cheap by construction: one map put per machine per tick, with no allocation beyond the small
     * record.
     */
    public static void report(UUID scopeKey, ServerLevel level, BlockPos pos, ResourceLocation nodeId,
                              int effectiveTicks, boolean supplied) {
        report(scopeKey, level, pos, nodeId, effectiveTicks, supplied, 0.0);
    }

    /** §74.1: the productivity-aware overload - the bonus is needed to project the magenta bar. */
    public static void report(UUID scopeKey, ServerLevel level, BlockPos pos, ResourceLocation nodeId,
                              int effectiveTicks, boolean supplied, double productivityBonus) {
        if (scopeKey == null || nodeId == null || effectiveTicks <= 0) {
            return;
        }
        MachineKey key = new MachineKey(level.dimension().location(), pos.immutable());
        Map<MachineKey, MachineReport> machines = REPORTS.computeIfAbsent(scopeKey, k -> new HashMap<>());
        MachineReport previous = machines.get(key);
        long inFlight = previous == null ? 0L : previous.inFlightWork();
        machines.put(key, new MachineReport(nodeId, effectiveTicks, supplied, productivityBonus, inFlight,
                level.getGameTime()));
    }

    /**
     * §81 [4] (2026-10-31): records how much §75 <b>prepaid</b> work this machine is still holding for
     * the node it last {@link #report}ed, so other machines can see it before buying a unit of their
     * own. Call it after {@link #report} each tick and again immediately after prepaying, so a
     * machine ticking later in the SAME tick already sees the charge.
     *
     * <p>Why here rather than in a registry of its own: this class already keeps exactly the right
     * index (per scope, per machine position, pruned by staleness), so a machine that stops ticking -
     * chunk unloaded, block broken - drops out of the reservation on its own with no teardown hook,
     * which is the property a bespoke map would have had to reinvent and would have got wrong.</p>
     */
    public static void updateInFlight(UUID scopeKey, ServerLevel level, BlockPos pos, long inFlightWork) {
        if (scopeKey == null) {
            return;
        }
        Map<MachineKey, MachineReport> machines = REPORTS.get(scopeKey);
        if (machines == null) {
            return;
        }
        MachineKey key = new MachineKey(level.dimension().location(), pos.immutable());
        MachineReport report = machines.get(key);
        if (report == null || report.inFlightWork() == inFlightWork) {
            return;
        }
        machines.put(key, new MachineReport(report.nodeId(), report.effectiveTicks(), report.supplied(),
                report.productivityBonus(), Math.max(0L, inFlightWork), report.lastSeenTick()));
    }

    /**
     * §81 [4]: total prepaid work OTHER machines are currently holding for {@code nodeId} in this
     * scope.
     *
     * <p>What this is for: §75's prepay gate was only "is the level already fully paid for", so on the
     * last remaining cycle of a node EVERY running machine bought a full pack set for it and
     * {@code contributeScienceWork} then clamped all but one of those contributions away. On a
     * {@code times: 1} node - of which the shipped data has many - ten labs therefore spent ten pack
     * sets to advance one cycle. Adding this sum to the banked work makes the gate "is the level
     * already paid for, counting what is in other machines", which bounds the surplus to under one
     * unit across the whole scope instead of one unit per machine.</p>
     *
     * @param exclude this machine's own position - its own charge must not block itself
     */
    public static long inFlightWorkFor(UUID scopeKey, ResourceLocation nodeId, ServerLevel level, BlockPos exclude) {
        if (scopeKey == null || nodeId == null) {
            return 0L;
        }
        Map<MachineKey, MachineReport> machines = REPORTS.get(scopeKey);
        if (machines == null) {
            return 0L;
        }
        MachineKey self = new MachineKey(level.dimension().location(), exclude.immutable());
        long sum = 0L;
        for (Map.Entry<MachineKey, MachineReport> entry : machines.entrySet()) {
            if (entry.getKey().equals(self) || !nodeId.equals(entry.getValue().nodeId())) {
                continue;
            }
            sum += Math.max(0L, entry.getValue().inFlightWork());
        }
        return sum;
    }

    /** Server shutdown / world switch: nothing here survives a server instance. */
    public static void clear() {
        REPORTS.clear();
        LAST_SENT.clear();
    }

    /**
     * Aggregation + push pass, driven from {@code ModEventHandler}'s server tick handler. Runs its
     * real work once every {@link #SYNC_INTERVAL_TICKS} ticks.
     */
    public static void tick(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        long gameTime = overworld.getGameTime();
        if (gameTime % SYNC_INTERVAL_TICKS != 0) {
            return;
        }
        prune(gameTime);

        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        LAST_SENT.keySet().retainAll(players.stream().map(ServerPlayer::getUUID).toList());

        Map<UUID, ResearchEtaPacket> perScope = new HashMap<>();
        for (ServerPlayer player : players) {
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            ResearchEtaPacket packet = perScope.computeIfAbsent(scopeKey, key -> estimate(overworld, key));
            if (!packet.equals(LAST_SENT.get(player.getUUID()))) {
                LAST_SENT.put(player.getUUID(), packet);
                NetworkHandler.sendEta(player, packet);
            }
        }
    }

    /** Drops reports from machines that have stopped reporting (unloaded chunk, broken block, or a
     * queue-head change that took them out of science-cycle mode). */
    private static void prune(long gameTime) {
        Iterator<Map.Entry<UUID, Map<MachineKey, MachineReport>>> scopes = REPORTS.entrySet().iterator();
        while (scopes.hasNext()) {
            Map<MachineKey, MachineReport> machines = scopes.next().getValue();
            machines.values().removeIf(report -> gameTime - report.lastSeenTick() > STALE_TICKS);
            if (machines.isEmpty()) {
                scopes.remove();
            }
        }
    }

    /**
     * Builds the snapshot for one scope. Every "cannot say" path returns
     * {@link ResearchEtaPacket#UNKNOWN_ETA} rather than a guess: no active node, a node whose
     * definition is gone, a legacy per-currency {@code cost} node (no cycle model to divide), a node
     * whose prerequisites are not met (§60 - it is not progressing at all, by design), and the
     * headline case of zero supplied machines.
     */
    private static ResearchEtaPacket estimate(ServerLevel overworld, UUID scopeKey) {
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> activeOpt = progress.activeNode();
        if (activeOpt.isEmpty()) {
            return ResearchEtaPacket.empty();
        }
        ResourceLocation activeId = activeOpt.get();

        int supplied = 0;
        int idle = 0;
        double cyclesPerTick = 0;
        // §74: the same machines' contribution expressed in shared-work units per tick. A machine
        // whose speed-adjusted cycle is `effectiveTicks` long covers one BASE cycle length
        // (`ticksPerUnit`) in that time, i.e. it contributes ticksPerUnit/effectiveTicks base ticks
        // of work per tick - which is just its speed multiplier, recovered from the one number the
        // machine already reports.
        double workPerTick = 0;
        List<MachineReport> suppliedMachines = new ArrayList<>();
        Map<MachineKey, MachineReport> machines = REPORTS.get(scopeKey);
        if (machines != null) {
            for (MachineReport report : machines.values()) {
                if (!activeId.equals(report.nodeId())) {
                    continue; // a machine still finishing a report for the previous queue head
                }
                if (report.supplied()) {
                    supplied++;
                    cyclesPerTick += 1.0 / report.effectiveTicks();
                    suppliedMachines.add(report);
                } else {
                    idle++;
                }
            }
        }

        ResearchNode node = ResearchDataManager.nodes().get(activeId);
        if (node == null || node.scienceCost().isEmpty()
                || !ResearchProgressStore.prerequisitesMet(overworld, scopeKey, activeId)
                || cyclesPerTick <= 0) {
            // §74: the shared work is still reported even when no estimate can be made - a stalled
            // lab must not make the progress bar disappear, only the countdown.
            long stalledWork = node == null ? 0L : progress.getScienceWork(activeId);
            return new ResearchEtaPacket(Optional.of(activeId), ResearchEtaPacket.UNKNOWN_ETA, supplied, idle,
                    stalledWork, 0L, 0L);
        }
        // §71 (F-7): the estimate is for FINISHING THE CURRENT LEVEL, using that level's own scaled
        // cycle count. Estimating "until the node is finally done" would be meaningless for an
        // infinite node and misleading for a finite one, since the player can dequeue it after any
        // level; the level currently running is the thing with a real, promise-able end.
        int level = progress.getCompletedLevels(activeId) + 1;
        int ticksPerUnit = node.effectiveProcessingTicks(level);
        long work = progress.getScienceWork(activeId);
        long total = ResearchWork.totalWork(ticksPerUnit, node.effectiveTimes(level));
        // §74: the estimate is now exact to the tick rather than rounded to whole cycles - the
        // remaining work and the rate it is being filled at are both known precisely, and the
        // in-flight partial cycle that §69 had to ignore is part of the shared pool now.
        double productivityPerTick = 0; // §74.1
        for (MachineReport report : suppliedMachines) {
            double speed = (double) ticksPerUnit / report.effectiveTicks();
            workPerTick += speed * ResearchWork.SCALE;
            productivityPerTick += speed * report.productivityBonus() * ResearchWork.SCALE;
        }
        long remainingWork = Math.max(0L, total - work);
        // §74.1: productivity shortens the research too - it is free work, so the estimate counts it.
        double effectiveRate = workPerTick + productivityPerTick;
        long etaTicks = effectiveRate <= 0 ? ResearchEtaPacket.UNKNOWN_ETA : (long) Math.ceil(remainingWork / effectiveRate);
        return new ResearchEtaPacket(Optional.of(activeId),
                (int) Math.min(etaTicks, Integer.MAX_VALUE), supplied, idle,
                work, Math.round(workPerTick), Math.round(productivityPerTick));
    }

    private ResearchEtaTracker() {
    }
}
