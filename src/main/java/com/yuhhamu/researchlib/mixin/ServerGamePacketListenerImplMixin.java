package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(
            method = "handleContainerClick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift = At.Shift.AFTER))
    private void researchlib$enterContainerClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        GenericCraftGate.enterPlayerInMenu(player, player.containerMenu);
    }

    @Inject(method = "handleContainerClick", at = @At("RETURN"))
    private void researchlib$exitContainerClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        GenericCraftGate.exit();
    }

    @Inject(
            method = "handleContainerButtonClick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift = At.Shift.AFTER))
    private void researchlib$enterButtonClick(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        GenericCraftGate.enterPlayerInMenu(player, player.containerMenu);
    }

    @Inject(method = "handleContainerButtonClick", at = @At("RETURN"))
    private void researchlib$exitButtonClick(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        GenericCraftGate.exit();
    }

    @Inject(
            method = "handleInteract",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift = At.Shift.AFTER))
    private void researchlib$enterInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        GenericCraftGate.enterPlayerAtEntity(player, packet.getTarget(player.serverLevel()));
    }

    @Inject(method = "handleInteract", at = @At("RETURN"))
    private void researchlib$exitInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
