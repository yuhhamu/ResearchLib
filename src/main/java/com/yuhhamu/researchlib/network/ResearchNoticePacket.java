package com.yuhhamu.researchlib.network;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: a short "why that did not work" line for the player who just asked for a research action -
 * the queue-cap / level-cap refusals produced by {@code ResearchProgressStore.QueueAddResult}.
 *
 * <p><b>2026-09-11 (実機検証 FAIL「研究GUIからアクションバーは非常に見づらい」)</b>: these lines used
 * to go straight to {@code ServerPlayer#displayClientMessage(.., true)}, i.e. the vanilla action
 * bar - which sits at the very bottom of the screen, behind the research tree GUI's own panels and
 * far from where the player is actually looking. The message now travels as this packet instead, and
 * the <em>client</em> decides where to put it: inside {@code ResearchTreeScreen} as an inline toast
 * while that screen is open, and on the action bar (the old behaviour) otherwise.</p>
 *
 * <p>Carries a translation key rather than a rendered {@link Component} so the receiving client
 * localises it, exactly like every other message key in this mod.</p>
 */
public record ResearchNoticePacket(String messageKey) {

    public static void encode(ResearchNoticePacket packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.messageKey());
    }

    public static ResearchNoticePacket decode(FriendlyByteBuf buf) {
        return new ResearchNoticePacket(buf.readUtf());
    }

    /**
     * §81 [16] (2026-10-31): the client-only work is behind {@link DistExecutor}.
     *
     * <p>This was the one S2C packet in the mod that touched {@code Minecraft} straight from the
     * common class - every other one delegates to a {@code client} package handler
     * ({@code ClientToastHandler}, {@code ClientBenchQteState}, ...). It happened not to crash a
     * dedicated server, because the handler body is only ever reached on a client, but it relied on
     * that accident: anything that evaluated the lambda server-side would have hit
     * {@code NoClassDefFoundError}. {@code DistExecutor.unsafeRunWhenOn} makes the guard explicit and
     * keeps the client classes out of the server's verification path.</p>
     *
     * <p><b>Known shortfall</b>: the ideal shape is a {@code client/ClientNoticeHandler} with the
     * body below, exactly like {@code ClientToastHandler} - the {@code client} package was out of
     * scope for this change, so it is noted rather than done.</p>
     */
    public static void handle(ResearchNoticePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (packet.messageKey() == null || packet.messageKey().isEmpty()) {
                return;
            }
            Component text = Component.translatable(packet.messageKey()).withStyle(ChatFormatting.YELLOW);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> showClientSide(text));
        });
        ctx.get().setPacketHandled(true);
    }

    /** §81 [16]: client-only; never called on a dedicated server (see {@link #handle}). */
    private static void showClientSide(Component text) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.screen instanceof com.yuhhamu.researchlib.client.ResearchTreeScreen tree) {
            tree.showNotice(text);
        } else if (minecraft.gui != null) {
            minecraft.gui.setOverlayMessage(text, false);
        }
    }
}
