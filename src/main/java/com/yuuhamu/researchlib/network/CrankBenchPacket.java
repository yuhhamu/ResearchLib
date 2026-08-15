package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.block.ResearchBenchMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S: one crank-button click on the research bench GUI. Carries no payload - the target bench is
 * resolved from whichever {@link ResearchBenchMenu} the sending player currently has open, exactly
 * like every other server-authoritative container action, rather than trusting a client-supplied
 * position.
 *
 * <p><b>Revised meaning</b>: the bench no longer processes its slot on click (that now happens
 * automatically every server tick while the GUI is open, see
 * {@code ResearchBenchBlockEntity#tickServer}). A click is now purely a QTE ("crank timing
 * challenge") hit-timing input, delegated to
 * {@link com.yuuhamu.researchlib.block.ResearchBenchBlockEntity#attemptQteHit}: it does nothing
 * unless a QTE window is currently active, and only counts as a "hit" (granting a temporary 1.5x
 * auto-crank speed boost) if the click lands inside that window's hit zone.</p>
 */
public record CrankBenchPacket() {

    public static void encode(CrankBenchPacket packet, FriendlyByteBuf buf) {
        // no payload
    }

    public static CrankBenchPacket decode(FriendlyByteBuf buf) {
        return new CrankBenchPacket();
    }

    public static void handle(CrankBenchPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null && player.containerMenu instanceof ResearchBenchMenu benchMenu) {
                benchMenu.blockEntity().attemptQteHit(player.getServer().overworld());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
