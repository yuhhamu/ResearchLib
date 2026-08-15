package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.client.ClientBenchQteState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: notifies a research bench GUI viewer that a new "crank timing challenge" (QTE) window has
 * started (see {@code ResearchBenchBlockEntity#startQte}). Carries the server's {@code gameTime} at
 * the moment the challenge began, the window's total display length, and the hit zone's start/end
 * offsets (both relative to {@code startGameTime}, in ticks) - so the client can render the moving
 * bar and hit zone purely from its own (server-synced) {@code Level#getGameTime()}, without any
 * further round-trips, via {@link ClientBenchQteState}.
 */
public record StartBenchQtePacket(long startGameTime, int displayTicks, int hitStartTick, int hitEndTick) {

    public static void encode(StartBenchQtePacket packet, FriendlyByteBuf buf) {
        buf.writeLong(packet.startGameTime());
        buf.writeVarInt(packet.displayTicks());
        buf.writeVarInt(packet.hitStartTick());
        buf.writeVarInt(packet.hitEndTick());
    }

    public static StartBenchQtePacket decode(FriendlyByteBuf buf) {
        return new StartBenchQtePacket(buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(StartBenchQtePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                ClientBenchQteState.start(packet.startGameTime(), packet.displayTicks(), packet.hitStartTick(), packet.hitEndTick()));
        ctx.get().setPacketHandled(true);
    }
}
