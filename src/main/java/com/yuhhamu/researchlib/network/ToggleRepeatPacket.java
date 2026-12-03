package com.yuhhamu.researchlib.network;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import org.slf4j.Logger;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * §72 (2026-09-10, ユーザー要望「無限研究には、キューのカードに🔁の様なアイコンを追加し、ここを
 * クリックすることで、完了時、最後尾に自動追加するようにしてください」): C2S toggle of the
 * "re-queue this infinite research when its level finishes" flag, sent by the repeat chip drawn on
 * an infinite node's queue card in {@code ResearchTreeScreen}.
 *
 * <p><b>Trust boundary</b> (same stance as {@code CreativeUnlockNodePacket} §58 and
 * {@code ReorderQueuePacket} §60): the client only decides where to <i>draw</i> the chip; whether
 * the flag may be set at all is re-derived server-side in
 * {@link ResearchProgressStore#toggleRepeat} from the authoritative node definition - it is refused
 * for anything that is not an <b>infinite</b> levelled node, so a modified client cannot mark an
 * ordinary or finite-levelled research to loop forever. A refusal changes nothing and is logged at
 * debug level only, following the "silently ignore, never crash" precedent of the other C2S
 * packets.</p>
 *
 * <p>The flag lives on {@code ScopeProgress} (§6.9 persistence, NBT key {@code repeat_nodes}), i.e.
 * it is per research scope rather than per player - matching every other piece of research state -
 * and is broadcast back through {@link NetworkHandler#syncToScope} inside
 * {@code SyncProgressPacket}, so every client in the scope sees the chip flip.</p>
 */
public record ToggleRepeatPacket(ResourceLocation nodeId) {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void encode(ToggleRepeatPacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static ToggleRepeatPacket decode(FriendlyByteBuf buf) {
        return new ToggleRepeatPacket(buf.readResourceLocation());
    }

    public static void handle(ToggleRepeatPacket packet, Supplier<NetworkEvent.Context> ctx) {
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
            // §81 [10]: setRepeat syncs the scope itself iff the flag actually moved.
            if (!ResearchProgressStore.toggleRepeat(overworld, scopeKey, packet.nodeId)) {
                LOGGER.debug("research_lib: ignoring repeat toggle for {} - not an infinite research", packet.nodeId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
