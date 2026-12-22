package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The spawner keeps the minecraft:spawner id, which the generic gate skips, so enter the player here. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.spawn.spawner.ApothSpawnerBlock", remap = false)
public abstract class ApothSpawnerBlockMixin {

    @Inject(method = {"use", "m_6227_"}, at = @At("HEAD"))
    private void researchlib$enter(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                   BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (player instanceof ServerPlayer serverPlayer) {
            GenericCraftGate.enterPlayer(serverPlayer);
        } else {
            GenericCraftGate.enterNothing();
        }
    }

    @Inject(method = {"use", "m_6227_"}, at = @At("RETURN"))
    private void researchlib$exit(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                  BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        GenericCraftGate.exit();
    }
}
