package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientBenchQteState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: the server's verdict for one crank click ({@code CrankBenchPacket}) - whether it landed
 * inside the QTE hit zone. Added 2026-09-11 for the 実機検証 FAIL「クランクでの加速が行えない」: the
 * speed boost itself was only ever visible as a slightly faster progress bar, so there was no way to
 * tell a successful hit from a miss, nor a miss from "the crank button does nothing".
 */
public record BenchQteResultPacket(boolean hit) {

    public static void encode(BenchQteResultPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.hit());
    }

    public static BenchQteResultPacket decode(FriendlyByteBuf buf) {
        return new BenchQteResultPacket(buf.readBoolean());
    }

    public static void handle(BenchQteResultPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientBenchQteState.recordResult(packet.hit()));
        ctx.get().setPacketHandled(true);
    }
}
