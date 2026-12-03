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
 * C2S: start researching a node (design doc §6.4).
 *
 * <p>§60 (2026-09-08): "start" now means "put this node at the head of the research queue", since
 * the queue's head <i>is</i> the node being researched. The old prerequisite gate was dropped on
 * purpose: per the same request, starting a node whose prerequisites are unmet is legal and pulls
 * every missing prerequisite into the queue ahead of it - that expansion happens server-side in
 * {@link ResearchProgressStore#startResearch} off the {@code ResolvedResearchGraph}, never from a
 * client-supplied list.</p>
 */
public record SelectNodePacket(ResourceLocation nodeId) {

    public static void encode(SelectNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static SelectNodePacket decode(FriendlyByteBuf buf) {
        return new SelectNodePacket(buf.readResourceLocation());
    }

    public static void handle(SelectNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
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
            // §6.10: trigger nodes are never selectable - they unlock on their own via
            // TriggerUnlockHandler, independent of the single-selection queue.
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
                        ResearchProgressStore.startResearch(overworld, scopeKey, packet.nodeId);
                // 2026-09-11 (実機検証 FAIL): the refusal used to go straight to the action bar,
                // which is unreadable from behind the research tree GUI. It now travels as a
                // ResearchNoticePacket and the client decides where to show it - inline inside
                // ResearchTreeScreen while that screen is open, action bar otherwise.
                NetworkHandler.sendResearchNotice(player, result.messageKey());
                // §81 [10]: no unconditional broadcast any more - ResearchProgressStore pushes a
                // snapshot itself, and only when the queue actually changed. This handler used to
                // fan a full progress snapshot out to the whole scope on EVERY packet, including the
                // extremely common "clicked 研究開始 on the node that is already the head" no-op.
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
