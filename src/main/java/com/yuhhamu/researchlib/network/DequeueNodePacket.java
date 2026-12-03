package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * C2S: remove one entry from the research queue (design doc §6.4).
 *
 * <p><b>§72 (2026-09-10)</b>: the queue became a multiset - the same levelled node can occupy
 * several entries, one per queued level - so a node id alone no longer names a card. The packet
 * therefore also carries the <b>queue index</b> of the card that was clicked, and the server
 * verifies that index still holds that node before removing anything
 * ({@link ResearchProgressStore#removeQueueEntry}); a stale snapshot deletes nothing rather than
 * deleting a neighbour. {@code index < 0} means "no particular card" and is what the id-only
 * removal paths send (right-click on a canvas node or a grid cell, which are not queue cards at
 * all); those drop the <b>last</b> occurrence, i.e. cancel the highest queued level.</p>
 */
public record DequeueNodePacket(ResourceLocation nodeId, int index) {

    /** Convenience for the id-only paths (canvas/grid right-click): remove the last occurrence. */
    public DequeueNodePacket(ResourceLocation nodeId) {
        this(nodeId, -1);
    }

    public static void encode(DequeueNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
        // +1 so the common "-1 = by id" case costs one byte instead of a five-byte negative VarInt.
        buf.writeVarInt(packet.index + 1);
    }

    public static DequeueNodePacket decode(FriendlyByteBuf buf) {
        ResourceLocation nodeId = buf.readResourceLocation();
        return new DequeueNodePacket(nodeId, buf.readVarInt() - 1);
    }

    public static void handle(DequeueNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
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
            // §81 [10]: removeQueueEntry syncs the scope itself iff it removed something.
            ResearchProgressStore.removeQueueEntry(overworld, scopeKey, packet.nodeId, packet.index);
        });
        ctx.get().setPacketHandled(true);
    }
}
