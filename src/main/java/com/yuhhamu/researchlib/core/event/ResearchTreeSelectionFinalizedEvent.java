package com.yuhhamu.researchlib.core.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.Map;

/**
 * Fired server-side once per server startup, after every registered {@code research_tree}'s
 * enable/disable state (design doc §13.9's 4-tier priority evaluation, {@code ResearchTreeState})
 * has been resolved for the current world. Lets a modpack author react to "which trees ended up
 * enabled for this world" - e.g. to provide an alternative onboarding path when a tree they expect
 * ended up disabled (§15.5's stated use case).
 *
 * <p><b>2026-08-15 implementation note</b>: §15.5's original design text describes this firing "the
 * moment the world-creation-time tree selection is finalized" - i.e. tied to the
 * {@code CreateWorldScreen} tab from §13.5. That tab is <b>not yet implemented</b> (§13.5 remains
 * the one open item under roadmap §16.1 item 5), so there is currently no real "world creation
 * choice was just locked in" moment to hook. Until §13.5 lands, this event is instead posted once
 * per {@code ServerStartingEvent} - the earliest point at which {@code ResearchTreeState}'s live
 * evaluation (config overrides + any {@code /research tree enable/disable} explicit choice +
 * per-tree {@code default_enabled}) is both available and stable for the session. This is a
 * reasonable stand-in (every tree's effective state genuinely has been "decided" for this session
 * by this point) but is not a strict one-time-per-world guarantee - a dedicated server restarted
 * multiple times against the same world will post this once per restart. Revisit this wiring
 * (move the post into wherever §13.5's tab commits its choice) once that UI exists.</p>
 *
 * <p>Not {@code Cancelable} (same policy as {@link ResearchNodeUnlockedEvent}).</p>
 */
public class ResearchTreeSelectionFinalizedEvent extends Event {

    private final ServerLevel level;
    private final Map<ResourceLocation, Boolean> resolvedTreeStates;

    public ResearchTreeSelectionFinalizedEvent(ServerLevel level, Map<ResourceLocation, Boolean> resolvedTreeStates) {
        this.level = level;
        this.resolvedTreeStates = Map.copyOf(resolvedTreeStates);
    }

    public ServerLevel level() {
        return level;
    }

    /** Every registered {@code research_tree} ID mapped to whether it ended up enabled. */
    public Map<ResourceLocation, Boolean> resolvedTreeStates() {
        return resolvedTreeStates;
    }
}
