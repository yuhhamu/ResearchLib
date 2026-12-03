package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.block.ResearchBenchMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S: one crank-button click on the research bench GUI. The target bench is resolved from whichever
 * {@link ResearchBenchMenu} the sending player currently has open, exactly like every other
 * server-authoritative container action, rather than trusting a client-supplied position.
 *
 * <p>The bench does not process its slot on click (that happens automatically every server tick
 * while the GUI is open, see {@code ResearchBenchBlockEntity#tickServer}). A click is purely a QTE
 * ("crank timing challenge") hit-timing input, delegated to
 * {@link com.yuhhamu.researchlib.block.ResearchBenchBlockEntity#attemptQteHit}: it does nothing
 * unless a QTE window is currently active, and only counts as a "hit" (granting a temporary 1.5x
 * auto-crank speed boost) if the click lands inside that window's hit zone.</p>
 *
 * <p><b>2026-09-11 (実機検証 FAIL「クランクでの加速が行えない」)</b>: the packet now carries the
 * client's own {@code Level#getGameTime()} at the moment of the click. The hit zone is a fraction of
 * a second wide, while the click only reaches the server a round trip later - judging the hit by the
 * server's arrival tick therefore made the challenge close to unwinnable on anything but a LAN-speed
 * connection. The server still decides (see {@code attemptQteHit}) and only trusts the supplied tick
 * when it is plausibly close to its own, so this cannot be used to claim a hit outside the window.</p>
 */
public record CrankBenchPacket(long clientGameTime) {

    public static void encode(CrankBenchPacket packet, FriendlyByteBuf buf) {
        buf.writeLong(packet.clientGameTime());
    }

    public static CrankBenchPacket decode(FriendlyByteBuf buf) {
        return new CrankBenchPacket(buf.readLong());
    }

    public static void handle(CrankBenchPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null && player.containerMenu instanceof ResearchBenchMenu benchMenu) {
                // §81 [11] (2026-10-31): the player is passed through now - attemptQteHit bounds the
                // trusted client clock drift by that player's own latency and rate-limits the clicks.
                com.yuhhamu.researchlib.block.ResearchBenchBlockEntity.QteAttempt attempt = benchMenu.blockEntity()
                        .attemptQte(player.getServer().overworld(), player, packet.clientGameTime());
                // The verdict goes back to the clicker: before this, a successful hit changed
                // nothing the bench GUI showed, so "did the crank do anything?" was unanswerable.
                // §93: an unjudged press (rate limit / window already scored) sends nothing, so a
                // second Space after a hit no longer overwrites 「成功!」 with 「ミス」.
                if (attempt != com.yuhhamu.researchlib.block.ResearchBenchBlockEntity.QteAttempt.IGNORED) {
                    NetworkHandler.sendBenchQteResult(player,
                            attempt == com.yuhhamu.researchlib.block.ResearchBenchBlockEntity.QteAttempt.HIT);
                }
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
