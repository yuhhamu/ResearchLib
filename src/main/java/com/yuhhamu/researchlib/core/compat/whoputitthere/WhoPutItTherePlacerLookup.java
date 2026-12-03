package com.yuhhamu.researchlib.core.compat.whoputitthere;

import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.whoputitthere.WhoPutItThereAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;
import java.util.UUID;

/**
 * The single place ResearchLib touches WhoPutItThere's API (design doc §66, 2026-09-08).
 *
 * <p>ResearchLib no longer records block placers itself: the {@code core.compat}
 * {@code MachineScopeRegistry}/{@code MachineScopeStore}/{@code MachinePlacementHandler}/
 * {@code TrackedMachineBlocks} quartet introduced in §12.5 and generalized in §12.7 has been
 * deleted outright in favour of WhoPutItThere, which is now a <b>mandatory</b> dependency and the
 * only source of "who placed this block". Which blocks get recorded is decided entirely by the
 * {@code #whoputitthere:tracked} block tag; ResearchLib ships its own
 * {@code data/whoputitthere/tags/blocks/tracked.json} ({@code "replace": false}) listing the
 * furnace family and campfires - the exact set the §12.5/§12.7 predicate used to cover.</p>
 *
 * <p><b>The recorded granularity differs, deliberately.</b> The old registry stored the <i>scope
 * key</i> (§6.5: team / server-wide / per-player UUID) resolved at placement time and froze it
 * forever. WhoPutItThere stores the <i>player</i> UUID, so the scope must be resolved at check
 * time, here, via {@link ResearchScopeResolver#resolveScopeKeyForPlayer(UUID)}. That is the better
 * behaviour and not merely a consequence of the migration: a player who joins (or leaves, or
 * switches) an FTB team afterwards, or a server that flips {@code per_player_scope}, previously
 * left blocks gated against a stale scope that could belong to nobody at all. Resolving late means
 * a machine is always gated by its placer's <i>current</i> research scope, which is what "this
 * block belongs to whoever put it there" was supposed to mean in the first place.</p>
 *
 * <p>Because the lookup is by player UUID rather than by online {@code ServerPlayer}, the placer
 * does not have to be online - FTB Teams' own {@code getTeamForPlayer(UUID)} works off the team
 * manager's persisted membership, not off a live player entity (see
 * {@code FtbTeamsScopeResolver}).</p>
 *
 * <p>Direct (non-reflective, non-{@code ModList}-guarded) use of the API is safe here precisely
 * because the dependency is mandatory: {@code mods.toml} refuses to load ResearchLib at all if
 * WhoPutItThere is absent, so there is no environment in which this class can load without its
 * import being resolvable.</p>
 */
public final class WhoPutItTherePlacerLookup {

    /** The UUID of the player who placed the block at {@code pos}, if WhoPutItThere recorded one. */
    public static Optional<UUID> placerOf(ServerLevel level, BlockPos pos) {
        return WhoPutItThereAPI.getPlacer(level, pos);
    }

    /**
     * The research scope (§6.5) that the placer of the block at {@code pos} currently belongs to,
     * or empty when the placement was never recorded - a block that predates this feature, one
     * placed by a dispenser or a piston, or one whose block is simply not in
     * {@code #whoputitthere:tracked}. Callers must treat empty as "unknown placer" and fail open
     * (see {@code MachineCraftGate}).
     */
    public static Optional<UUID> placerScopeOf(ServerLevel level, BlockPos pos) {
        return placerOf(level, pos).map(placer -> ResearchScopeResolver.get().resolveScopeKeyForPlayer(placer));
    }

    private WhoPutItTherePlacerLookup() {
    }
}
