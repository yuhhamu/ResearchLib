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
 * §63 (2026-09-08, user request "§58の即時解禁ボタンの対になる再ロック操作"): C2S request to put an
 * already-unlocked {@code nodeId} back into the locked state for the sender's research scope, sent
 * by {@code ResearchTreeScreen}'s creative-only "再ロック" button.
 *
 * <p><b>Why a separate packet rather than a mode flag on {@link CreativeUnlockNodePacket}.</b>
 * The two operations are opposites, not variants: they call different store methods, have different
 * preconditions (unlock refuses an already-unlocked node, relock requires one), and §58's unlock
 * path is verified working - folding a discriminator into it would put the working path and the new
 * one behind the same decode/branch. This codebase already has exactly this shape for an opposite
 * pair ({@link EnqueueNodePacket} / {@link DequeueNodePacket} are two packets, not one with a
 * boolean), and packet ids are assigned in registration order in {@link NetworkHandler#register},
 * so appending one at the end shifts no existing id.
 *
 * <p><b>Permission / trust boundary.</b> Identical to {@link CreativeUnlockNodePacket}: the client
 * only <i>draws</i> the button in creative, but this handler re-derives creative mode server-side
 * from the authoritative {@link ServerPlayer#gameMode} /
 * {@link net.minecraft.server.level.ServerPlayerGameMode#isCreative()} pair (not
 * {@code Player#isCreative()}, which reads the client-synced {@code Abilities#instabuild} flag),
 * and refuses a non-creative sender with no state change and no response packet, logging at debug
 * level only.
 *
 * <p><b>Relock path.</b> Reuses {@link ResearchProgressStore#adminRevoke} - the same method
 * {@code /research revoke} (§15.2) calls - so there is exactly one relock routine in the codebase.
 * §63 extended that method to clear the node's accumulated progress and to post
 * {@code ResearchNodeRevokedEvent}, which {@code ModEventHandler} turns into the
 * {@code VanillaRecipeLockSync#syncPlayer} re-convergence that actually strips the recipes back out
 * of the player's recipe book (§52.5) - without it the node would merely stop counting as unlocked
 * while every recipe it had granted stayed craftable until the next login. The follow-up
 * {@link NetworkHandler#syncToScope(ServerLevel, UUID)} mirrors what the command does, so every
 * client in the scope immediately sees the node go back to its locked/reachable colouring.
 *
 * <p><b>Scope of the operation.</b> Deliberately one node only. Downstream nodes that were unlocked
 * while this one was available stay unlocked (§15.2's "revoke is not an undo"), and that is not a
 * consistency bug for the lock system: recipe/item/action gating is recomputed as an OR across
 * every revealer node, so anything another still-unlocked node also reveals correctly stays
 * unlocked. The node is not re-queued either - relocking is a testing tool, not a research
 * cancellation.
 */
public record CreativeRelockNodePacket(ResourceLocation nodeId) {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void encode(CreativeRelockNodePacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.nodeId);
    }

    public static CreativeRelockNodePacket decode(FriendlyByteBuf buf) {
        return new CreativeRelockNodePacket(buf.readResourceLocation());
    }

    public static void handle(CreativeRelockNodePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            if (!player.gameMode.isCreative()) {
                LOGGER.debug("research_lib: ignoring CreativeRelockNodePacket for {} from non-creative player {}",
                        packet.nodeId, player.getGameProfile().getName());
                return;
            }
            if (!ResearchDataManager.nodes().containsKey(packet.nodeId)) {
                // Unknown node id (stale client data / hand-crafted packet). adminRevoke would still
                // happily drop the id from the unlocked set, but a node that no longer exists cannot
                // be gating anything either, so refuse explicitly instead of writing to the save data.
                return;
            }
            ServerLevel overworld = player.getServer().overworld();
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            if (ResearchProgressStore.adminRevoke(overworld, scopeKey, packet.nodeId)) {
                NetworkHandler.syncToScope(overworld, scopeKey);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
