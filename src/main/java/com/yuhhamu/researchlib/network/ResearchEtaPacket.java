package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientResearchEta;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * §69 (F-4) S2C: the completion estimate for the scope's current research.
 *
 * <p><b>Why a separate packet rather than more fields on {@link SyncProgressPacket} (§60):</b>
 * {@code SyncProgressPacket} is a full progress snapshot sent on an <em>event</em> - a completed
 * cycle, a queue edit, a login - and carries the whole unlocked set plus every node's accumulated
 * progress. The estimate changes continuously while nothing else does (it is a function of how many
 * labs are fed right now), so piggybacking on it would have meant either an ETA that only refreshes
 * when a cycle completes - i.e. as rarely as once every 15 seconds on a slow node, which is exactly
 * when a player most wants to know - or re-broadcasting the entire snapshot twice a second. This
 * payload is four small fields and is only sent when its own content actually changes (see
 * {@code ResearchEtaTracker}), so the added traffic is far below what one extra
 * {@code SyncProgressPacket} per second would have cost.</p>
 *
 * @param nodeId          the node the estimate is about (the queue head, §60), or empty when nothing
 *                        is being researched - the client must check this against its own idea of
 *                        the active node and ignore a stale estimate rather than show it for the
 *                        wrong research.
 * @param etaTicks        estimated ticks remaining, or {@link #UNKNOWN_ETA} when no estimate can be
 *                        made (see {@code ResearchEtaTracker#estimate} for every such case).
 * @param activeMachines  labs/benches currently working on this node with every required pack
 *                        present and power available.
 * @param idleMachines    labs/benches assigned to this node that are stalled (missing a pack, or
 *                        out of power). Never included in the rate - reported only so the HUD can
 *                        say why nothing is moving.
 * @param work            §74: the scope's shared work total for {@code nodeId} at the moment this
 *                        snapshot was taken ({@code ResearchWork} units).
 * @param workPerTick     §74: the combined contribution of every supplied machine, per tick, in the
 *                        same units. Together with {@code work} this lets the client draw a bar that
 *                        moves every frame instead of only when a cycle boundary is crossed - the
 *                        estimate already had to compute exactly this number, so it costs nothing.
 * @param productivityPerTick §74.1/§75: the combined free work productivity modules are producing
 *                        across the scope, per tick. Only the completion estimate uses it - the
 *                        magenta bar itself is per-machine now (see {@code ResearchLabBlockEntity}),
 *                        because a scope-wide one lit up on every lab in the world.
 */
public record ResearchEtaPacket(
        Optional<ResourceLocation> nodeId,
        int etaTicks,
        int activeMachines,
        int idleMachines,
        long work,
        long workPerTick,
        long productivityPerTick
) {

    /** Sentinel for "no estimate possible" - never a real duration. */
    public static final int UNKNOWN_ETA = -1;

    private static final ResearchEtaPacket EMPTY = new ResearchEtaPacket(Optional.empty(), UNKNOWN_ETA, 0, 0, 0L, 0L, 0L);

    /** Nothing is being researched in this scope. */
    public static ResearchEtaPacket empty() {
        return EMPTY;
    }

    public boolean hasEta() {
        return etaTicks >= 0;
    }

    public static void encode(ResearchEtaPacket packet, FriendlyByteBuf buf) {
        buf.writeOptional(packet.nodeId, FriendlyByteBuf::writeResourceLocation);
        buf.writeVarInt(packet.etaTicks + 1); // shifted so UNKNOWN_ETA (-1) stays VarInt-cheap
        buf.writeVarInt(packet.activeMachines);
        buf.writeVarInt(packet.idleMachines);
        buf.writeVarLong(packet.work);
        buf.writeVarLong(packet.workPerTick);
        buf.writeVarLong(packet.productivityPerTick);
    }

    public static ResearchEtaPacket decode(FriendlyByteBuf buf) {
        Optional<ResourceLocation> nodeId = buf.readOptional(FriendlyByteBuf::readResourceLocation);
        int etaTicks = buf.readVarInt() - 1;
        int activeMachines = buf.readVarInt();
        int idleMachines = buf.readVarInt();
        long work = buf.readVarLong();
        long workPerTick = buf.readVarLong();
        long productivityPerTick = buf.readVarLong();
        return new ResearchEtaPacket(nodeId, etaTicks, activeMachines, idleMachines, work, workPerTick,
                productivityPerTick);
    }

    public static void handle(ResearchEtaPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchEta.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
