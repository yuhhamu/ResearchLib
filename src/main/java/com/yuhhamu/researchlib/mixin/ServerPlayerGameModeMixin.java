package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void researchlib$enterUseOn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                        BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        GenericCraftGate.enterPlayerAtBlock(player, level.getBlockState(hit.getBlockPos()));
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void researchlib$exitUseOn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                       BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        GenericCraftGate.exit();
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void researchlib$enterUseItem(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                          CallbackInfoReturnable<InteractionResult> cir) {
        GenericCraftGate.enterPlayerWithItem(player, stack);
    }

    @Inject(method = "useItem", at = @At("RETURN"))
    private void researchlib$exitUseItem(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                         CallbackInfoReturnable<InteractionResult> cir) {
        GenericCraftGate.exit();
    }
}
