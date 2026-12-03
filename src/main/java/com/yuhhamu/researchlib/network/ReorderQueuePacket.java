package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * C2S: drag-reorder the research queue (design doc §6.4, §60).
 *
 * <p>Carries the full intended order rather than a (from, to) index pair on purpose: an index pair
 * is only meaningful against the exact queue snapshot the client was looking at, whereas the full
 * list lets the server verify it against the authoritative queue before applying anything. That
 * validation lives in {@link ResearchProgressStore#reorderQueue} - the payload must be a pure
 * permutation of the current queue. <b>§72 (2026-09-10)</b>: the queue is a multiset now (one entry
 * per queued level of a levelled research), so "permutation" is checked as <b>multiset equality</b>
 * - same length and the same number of occurrences of every id - rather than §60's "same set and no
 * duplicates", which would have rejected every reorder of a queue holding a repeated node. It is
 * exactly as strict: anything else is dropped with a debug log and no state change, so this packet
 * still cannot add, remove or duplicate a queue entry regardless of what a modified client sends.
 * The 512-entry decode cap is a cheap guard against an oversized payload being allocated before that
 * check even runs, and matches {@code ScopeProgress#MAX_QUEUE_SIZE}.</p>
 *
 * <p><b>§61 (2026-09-08)</b>: a validated permutation is additionally normalized server-side so that
 * every queued prerequisite precedes the node needing it (see
 * {@code ResearchProgressStore#normalizeQueueOrder}), i.e. the stored order may differ from the one
 * sent. §81 [10]: the broadcast is no longer issued here at all -
 * {@code ResearchProgressStore#reorderQueue} pushes the snapshot itself, and only when the stored
 * order really changed. A rejected or no-op reorder therefore sends nothing, which is correct
 * precisely because the client keeps no local copy of the queue: there is nothing to undo.</p>
 */
public record ReorderQueuePacket(List<ResourceLocation> newOrder) {

    /** Far above any plausible queue length (the shipped tree has 159 nodes) - purely an anti-abuse cap. */
    private static final int MAX_ENTRIES = 512;

    public static void encode(ReorderQueuePacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.newOrder, FriendlyByteBuf::writeResourceLocation);
    }

    /**
     * §81 [9] (2026-10-31): the size is read and validated <b>before</b> anything is allocated.
     *
     * <p>The old form passed {@code size -> new ArrayList<>(Math.min(size, MAX_ENTRIES))} to
     * {@code readCollection}, which bounded only the list's INITIAL CAPACITY - {@code readCollection}
     * then loops the declared {@code size} times regardless, so a header claiming 2,000,000 entries
     * was read in full (every one of them a {@code ResourceLocation}) before
     * {@code ResearchProgressStore#reorderQueue}'s permutation check got the chance to reject it. A
     * negative VarInt was worse: {@code new ArrayList<>(-1)} throws {@link IllegalArgumentException}
     * inside the decoder, i.e. before {@code setPacketHandled}, which Forge turns into a disconnect
     * rather than a dropped packet.</p>
     *
     * <p>An out-of-range size decodes as an empty order, which {@code reorderQueue} rejects as "not a
     * permutation of the current queue" with its existing debug log and no state change.</p>
     */
    public static ReorderQueuePacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            return new ReorderQueuePacket(List.of());
        }
        List<ResourceLocation> order = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            order.add(buf.readResourceLocation());
        }
        return new ReorderQueuePacket(order);
    }

    public static void handle(ReorderQueuePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            if (!NetworkHandler.allowQueueAction(player)) {
                return; // §81 [10]: per-player rate limit, see NetworkHandler#allowQueueAction
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            // §81 [10]: reorderQueue syncs the scope itself iff the stored order actually changed.
            // The unconditional broadcast that used to be here fired even for a rejected payload.
            ResearchProgressStore.reorderQueue(overworld, scopeKey, packet.newOrder);
        });
        ctx.get().setPacketHandled(true);
    }
}
