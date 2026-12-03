package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientBenchQteState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: notifies a research bench GUI viewer that a new "crank timing challenge" (QTE) is coming (see
 * {@code ResearchBenchBlockEntity#startQte}). Carries the server's {@code gameTime} at the moment the
 * <b>telegraph</b> began, how many ticks of telegraph (lead-in) precede the hit window, the window's
 * total display length, and the hit zone's start/end offsets (both relative to the moment the window
 * itself opens, i.e. {@code telegraphGameTime + leadTicks}, in ticks) - so the client can render the
 * approach animation, the moving bar and the hit zone purely from its own (server-synced)
 * {@code Level#getGameTime()}, without any further round-trips, via {@link ClientBenchQteState}.
 *
 * <p>2026-09-11 (実機検証 FAIL「事前予告なしに出てくるため達成が困難」): {@code leadTicks} is the new
 * field. Before it the packet was sent at the very instant the hit window opened, so the bar simply
 * appeared with no warning; now the server sends it {@code leadTicks} ticks early and the client
 * spends that time showing where the hit zone will be and counting down to it.</p>
 */
public record StartBenchQtePacket(long telegraphGameTime, int leadTicks, int displayTicks, int hitStartTick, int hitEndTick) {

    public static void encode(StartBenchQtePacket packet, FriendlyByteBuf buf) {
        buf.writeLong(packet.telegraphGameTime());
        buf.writeVarInt(packet.leadTicks());
        buf.writeVarInt(packet.displayTicks());
        buf.writeVarInt(packet.hitStartTick());
        buf.writeVarInt(packet.hitEndTick());
    }

    public static StartBenchQtePacket decode(FriendlyByteBuf buf) {
        return new StartBenchQtePacket(buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(StartBenchQtePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                ClientBenchQteState.start(packet.telegraphGameTime(), packet.leadTicks(), packet.displayTicks(),
                        packet.hitStartTick(), packet.hitEndTick()));
        ctx.get().setPacketHandled(true);
    }
}
