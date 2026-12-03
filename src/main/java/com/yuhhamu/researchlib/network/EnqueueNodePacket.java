package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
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
 * C2S: append a node to the research queue (design doc §6.4).
 *
 * <p>§60 (2026-09-08): the node's still-missing prerequisites are appended ahead of it, computed
 * server-side from the {@code ResolvedResearchGraph} (see
 * {@link ResearchProgressStore#enqueueWithPrerequisites}) - the client never supplies an order.</p>
 */
public record EnqueueNodePacket(ResourceLocation nodeId) {

    public static void encode(EnqueueNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static EnqueueNodePacket decode(FriendlyByteBuf buf) {
        return new EnqueueNodePacket(buf.readResourceLocation());
    }

    public static void handle(EnqueueNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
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
            ResearchNode node = ResearchDataManager.nodes().get(packet.nodeId);
            // §6.10: trigger nodes never enter the queue - see SelectNodePacket for the same guard.
            if (node != null && node.trigger().isEmpty()
                    && !ResearchDataManager.graph().isExcluded(packet.nodeId)
                    // §71 (F-7): "not unlocked" is no longer the same thing as "researchable" -
                    // a levelled node is unlocked from level 1 onward while still having levels left.
                    && ResearchProgressStore.isResearchable(overworld, scopeKey, packet.nodeId)) {
                // §72: the queue accepts duplicates of a levelled node (one entry = one level), so
                // the call can now be refused by a cap rather than by "already queued". A refusal is
                // reported to the sender instead of vanishing silently, per the §72 request that the
                // reason be visible.
                ResearchProgressStore.QueueAddResult result =
                        ResearchProgressStore.enqueueWithPrerequisites(overworld, scopeKey, packet.nodeId);
                // 2026-09-11 (実機検証 FAIL): the refusal used to go straight to the action bar,
                // which is unreadable from behind the research tree GUI. It now travels as a
                // ResearchNoticePacket and the client decides where to show it - inline inside
                // ResearchTreeScreen while that screen is open, action bar otherwise.
                NetworkHandler.sendResearchNotice(player, result.messageKey());
                // §81 [10]: see SelectNodePacket - the store syncs on an actual change now.
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
