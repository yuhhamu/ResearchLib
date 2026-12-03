package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.ResearchEtaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * §69 (F-4): client-side cache of the last {@link ResearchEtaPacket}, plus the one place that turns
 * it into display text. The HUD ({@code ResearchHudOverlay}), the queue-head card tooltip and the
 * detail panel ({@code ResearchTreeScreen}) all read the wording from here, so the three can never
 * disagree about what "no lab running" or "about 5 minutes left" looks like.
 *
 * <p>Every accessor is guarded by "does the estimate still describe the node being asked about":
 * the estimate is pushed at most twice a second while the queue head can change instantly on a
 * click, so an estimate for the previous research must read as "unknown" rather than be shown
 * against the new one.</p>
 */
public final class ClientResearchEta {

    private static volatile ResearchEtaPacket current = ResearchEtaPacket.empty();
    /** §74: when {@link #current}'s work figure was received, for the interpolation in
     * {@link #smoothWork}. {@code System.nanoTime} rather than a game tick so the bar also advances
     * between ticks, which is what makes it read as motion rather than as a 20 Hz staircase. */
    private static volatile long workBaselineNanos = 0L;
    /** §74: set when an authoritative {@code SyncProgressPacket} arrives, which supersedes whatever
     * this estimate was interpolating from until the next estimate lands. */
    private static volatile boolean workBaselineStale = true;

    public static void apply(ResearchEtaPacket packet) {
        current = packet;
        workBaselineNanos = System.nanoTime();
        workBaselineStale = false;
    }

    /** §74: called from {@code ClientResearchProgress#apply} - see {@link #workBaselineStale}. */
    public static void invalidateWorkBaseline() {
        workBaselineStale = true;
    }

    /**
     * §81: drops the cached estimate, called from the {@code ClientPlayerNetworkEvent.LoggingOut}
     * handler. These are {@code static} fields, so the last world's "残り約3分" would otherwise still
     * be the answer for its node id after disconnecting - and {@link #smoothWork} would interpolate
     * from a {@code nanoTime} baseline taken in a session that no longer exists.
     */
    public static void reset() {
        current = ResearchEtaPacket.empty();
        workBaselineNanos = 0L;
        workBaselineStale = true;
    }

    /**
     * §74: the shared work of {@code nodeId} as it should be drawn this frame - the authoritative
     * value carried forward at the rate the server last reported, clamped so it can neither run
     * backwards nor overshoot the level's total.
     *
     * @param authoritative the last value from {@code SyncProgressPacket} (which is exact but only
     *                      arrives on cycle boundaries)
     * @param total         the level's whole work cost, the ceiling to clamp to
     */
    public static double smoothWork(ResourceLocation nodeId, long authoritative, long total) {
        ResearchEtaPacket snapshot = current;
        if (workBaselineStale || !describes(nodeId)) {
            return authoritative;
        }
        // §76: never fall back to {@code authoritative} just because nothing is contributing right
        // now. A lab whose power is cut mid-cycle reports workPerTick == 0, but the estimate's own
        // work figure is still the freshest one the client has - the authoritative value only
        // arrives on cycle boundaries - so returning it made the bar visibly snap back to the end
        // of the previous cycle while the server had in fact kept the progress (実機検証 FAIL
        // 「見た目上1つ前のサイクルの完了時点までバーが戻るが、電力を供給すると進捗が維持されている」).
        double floor = Math.max(authoritative, snapshot.work());
        if (snapshot.workPerTick() <= 0) {
            return total <= 0 ? floor : Math.min(total, floor);
        }
        double elapsedTicks = (System.nanoTime() - workBaselineNanos) / 50_000_000.0;
        double projected = snapshot.work() + snapshot.workPerTick() * Math.max(0.0, elapsedTicks);
        return Math.min(total <= 0 ? projected : total, Math.max(floor, projected));
    }

    /** True when the cached estimate was computed for {@code nodeId}. */
    private static boolean describes(ResourceLocation nodeId) {
        ResearchEtaPacket snapshot = current;
        return nodeId != null && snapshot.nodeId().isPresent() && snapshot.nodeId().get().equals(nodeId);
    }

    /** Machines actively feeding {@code nodeId} right now, or 0 when unknown. */
    public static int activeMachines(ResourceLocation nodeId) {
        return describes(nodeId) ? current.activeMachines() : 0;
    }

    /** Machines assigned to {@code nodeId} but stalled (out of packs or power), or 0 when unknown. */
    public static int idleMachines(ResourceLocation nodeId) {
        return describes(nodeId) ? current.idleMachines() : 0;
    }

    /** Estimated ticks remaining for {@code nodeId}, or {@link ResearchEtaPacket#UNKNOWN_ETA}. */
    public static int etaTicks(ResourceLocation nodeId) {
        ResearchEtaPacket snapshot = current;
        return describes(nodeId) ? snapshot.etaTicks() : ResearchEtaPacket.UNKNOWN_ETA;
    }

    /**
     * The single status line for {@code nodeId}: either "残り約◯分" or, when no estimate can be
     * made, the reason in its place. Returns {@code null} when there is nothing to say at all
     * (the node is not the one being researched), so callers can simply skip the line.
     *
     * <p>Rounding is deliberately coarse - whole minutes, with everything below a minute collapsing
     * into a single "less than a minute" phrase - because the underlying estimate is refreshed twice
     * a second and a seconds-precision countdown would flicker on every push. Minutes only change
     * once a minute, so the line is visually stable.</p>
     */
    public static Component statusLine(ResourceLocation nodeId) {
        if (!describes(nodeId)) {
            return null;
        }
        ResearchEtaPacket snapshot = current;
        if (!snapshot.hasEta()) {
            return Component.translatable("gui.research_lib.eta.no_machine").withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("gui.research_lib.eta.remaining", formatDuration(snapshot.etaTicks()))
                .withStyle(ChatFormatting.GREEN);
    }

    /**
     * The "how many machines" line for {@code nodeId}, or {@code null} when none are known at all
     * (in which case {@link #statusLine} already says "no lab running" and a "0 labs" line would be
     * pure repetition).
     */
    public static Component machineLine(ResourceLocation nodeId) {
        if (!describes(nodeId)) {
            return null;
        }
        ResearchEtaPacket snapshot = current;
        if (snapshot.activeMachines() <= 0 && snapshot.idleMachines() <= 0) {
            return null;
        }
        // §81: built with copy().append() rather than the old
        // {@code Component.literal(line.getString() + " ")}. Flattening a translatable component
        // through getString() threw away its structure - the formatted arguments, any style the
        // language file's own component carried, and (on a client whose language file is missing the
        // key) the fallback behaviour - leaving a plain literal that only happened to look right.
        MutableComponent line = Component.translatable("gui.research_lib.eta.machines", snapshot.activeMachines()).copy();
        if (snapshot.idleMachines() > 0) {
            line = line.append(Component.literal(" "))
                    .append(Component.translatable("gui.research_lib.eta.machines_idle", snapshot.idleMachines()));
        }
        return line.withStyle(ChatFormatting.GRAY);
    }

    /**
     * Ticks -> "◯分" / "◯時間◯分". Rounded <b>up</b> to whole minutes with a floor of one, so an
     * estimate of a few seconds reads "about 1 minute" rather than "about 0 minutes" - and so the
     * displayed number never reaches zero while the research is still running.
     */
    public static Component formatDuration(int ticks) {
        int totalMinutes = Math.max(1, (int) Math.ceil(ticks / (20.0 * 60.0)));
        if (totalMinutes < 60) {
            return Component.translatable("gui.research_lib.eta.minutes", totalMinutes);
        }
        return Component.translatable("gui.research_lib.eta.hours", totalMinutes / 60, totalMinutes % 60);
    }

    private ClientResearchEta() {
    }
}
