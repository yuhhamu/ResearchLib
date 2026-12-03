package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientEditorData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** S2C: reports whether a {@link SaveEditorDataPacket} succeeded, and why not when it didn't. */
public record EditorSaveResultPacket(boolean success, String message) {

    public static void encode(EditorSaveResultPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.success);
        buf.writeUtf(packet.message, 32767);
    }

    public static EditorSaveResultPacket decode(FriendlyByteBuf buf) {
        return new EditorSaveResultPacket(buf.readBoolean(), buf.readUtf(32767));
    }

    public static void handle(EditorSaveResultPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientEditorData.applySaveResult(packet));
        ctx.get().setPacketHandled(true);
    }
}
