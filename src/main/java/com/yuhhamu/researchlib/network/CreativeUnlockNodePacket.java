package com.yuhhamu.researchlib.network;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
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
 * §58 (2026-09-08, user request "クリエイティブに限り、研究の即時アンロックボタンを追加してください"):
 * C2S request to instantly unlock {@code nodeId} for the sender's research scope, sent by
 * {@code ResearchTreeScreen}'s creative-only "即時解禁" button in the detail panel header.
 *
 * <p><b>Permission / trust boundary.</b> The client-side button is only <i>drawn</i> when
 * {@code Minecraft.getInstance().player.isCreative()}, but that is UX only - a packet handler is a
 * completely separate entry point that any modified client can hit at will, so it must never lean
 * on the sender having drawn (or even had) the button. This handler therefore re-derives creative
 * mode <b>server-side</b> from the authoritative {@link ServerPlayer#gameMode} /
 * {@link net.minecraft.server.level.ServerPlayerGameMode#isCreative()} pair - the same object
 * vanilla's own {@code ServerGamePacketListenerImpl} consults for creative-only actions such as
 * {@code ServerboundSetCreativeModeSlotPacket} - rather than from {@code Player#isCreative()},
 * which merely reads the {@code Abilities#instabuild} flag that travels to the client and can be
 * desynced. Both members were verified to exist in 1.20.1 before use: {@code
 * ServerPlayerGameMode#isCreative()Z} via {@code diagnostics_verifyMixinTarget}, and the {@code
 * public final ServerPlayerGameMode gameMode} field via {@code javap -p} against
 * {@code forge-1.20.1-47.4.6_mapped_official_1.20.1-recomp.jar}. A non-creative sender is refused
 * without any state change and without any response packet (a hostile client must not be able to
 * probe anything through the response-or-not either); the refusal is only logged at debug level,
 * following {@link RequestLockStatusPacket}'s "silently ignore, never crash" precedent.
 *
 * <p><b>Unlock path.</b> Deliberately reuses {@link ResearchProgressStore#adminGrant} - the exact
 * method {@code /research grant} (§15.2) already calls - rather than writing a second unlock
 * routine. That keeps the {@code unlocks}/{@code reveals} effects, the §52 lock-index rebuild and
 * vanilla recipe-book re-sync (both driven off the {@code ResearchNodeUnlockedEvent} that method
 * posts, see {@code ModEventHandler}), the queue/selection advance, and the §15.3 unlock toast all
 * firing exactly as an ordinary unlock would. The follow-up
 * {@link NetworkHandler#syncToScope(ServerLevel, UUID)} mirrors what the command does right after
 * its own {@code adminGrant} call, so every client in the scope sees the new progress immediately.
 */
public record CreativeUnlockNodePacket(ResourceLocation nodeId) {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void encode(CreativeUnlockNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static CreativeUnlockNodePacket decode(FriendlyByteBuf buf) {
        return new CreativeUnlockNodePacket(buf.readResourceLocation());
    }

    public static void handle(CreativeUnlockNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            if (!player.gameMode.isCreative()) {
                LOGGER.debug("research_lib: ignoring CreativeUnlockNodePacket for {} from non-creative player {}",
                        packet.nodeId, player.getGameProfile().getName());
                return;
            }
            if (!ResearchDataManager.nodes().containsKey(packet.nodeId)) {
                // Unknown node id (stale client data / hand-crafted packet): adminGrant would no-op
                // anyway, this branch only exists so the case is explicit rather than incidental.
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            if (ResearchProgressStore.adminGrant(overworld, scopeKey, packet.nodeId)) {
                NetworkHandler.syncToScope(overworld, scopeKey);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
