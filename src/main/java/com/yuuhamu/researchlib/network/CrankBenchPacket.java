package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.block.ResearchBenchMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S: one "crank turn" on the research bench GUI's crank button (design doc §6.12's confirmed
 * 即時処理方式). Carries no payload - the target bench is resolved from whichever
 * {@link ResearchBenchMenu} the sending player currently has open, exactly like every other
 * server-authoritative container action, rather than trusting a client-supplied position.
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
                benchMenu.blockEntity().crank(player.getServer().overworld());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
