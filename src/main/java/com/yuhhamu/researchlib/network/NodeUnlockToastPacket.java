package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientToastHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: one-shot "show the unlock toast for this node" notification (design doc §15.3). Carries
 * only {@code nodeId} - title/icon are resolved client-side from the already-synced
 * {@link com.yuhhamu.researchlib.client.ClientResearchTreeData} (populated by {@link TreeSyncPacket},
 * which itself already applies the graph's icon-fallback resolution, §13.10), so this packet never
 * needs to duplicate that data or its fallback logic.
 *
 * <p>Sent by {@code ModEventHandler#onResearchNodeUnlockedNotify} for every online player in the
 * unlocking scope, unless the node's {@code display.silent} opts out (§15.3). Distinct from - and
 * sent independently of - {@link SyncProgressPacket}'s state resync: this is a fire-once event, not
 * a state snapshot, so a client that missed it (e.g. was offline) will simply never see that
 * particular toast, which is the intended behavior (a toast is a live notification, not a
 * catch-up log).</p>
 */
public record NodeUnlockToastPacket(ResourceLocation nodeId) {

    public static void encode(NodeUnlockToastPacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static NodeUnlockToastPacket decode(FriendlyByteBuf buf) {
        return new NodeUnlockToastPacket(buf.readResourceLocation());
    }

    public static void handle(NodeUnlockToastPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientToastHandler.showNodeUnlockToast(packet.nodeId()));
        ctx.get().setPacketHandled(true);
    }
}
