package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.lock.BlockLockKind;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FTB Ultimine's block breaking goes through {@code ServerPlayerGameMode#destroyBlock}, so the break and
 * tool locks already apply per block. Its right-click features change blocks with {@code setBlock} and
 * post no event: a USE-locked hoe / axe / shovel would still work (the denial on {@code RightClickBlock}
 * does not stop Ultimine), and crops would be harvested past the crop_harvest and break locks.
 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbultimine.RightClickHandlers", remap = false)
public abstract class FtbUltimineRightClickMixin {

    @Shadow(remap = false)
    private static boolean isHarvestable(BlockState state) {
        throw new AssertionError();
    }

    @Inject(method = {"farmlandConversion", "axeStripping", "shovelFlattening"}, at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseLockedTool(ServerPlayer player, InteractionHand hand, BlockPos pos,
                                                     @Coerce Object data, CallbackInfoReturnable<Integer> cir) {
        if (ElementLockEventHandler.isItemLockedFor(player,
                BuiltInRegistries.ITEM.getKey(player.getItemInHand(hand).getItem()), ItemLockKind.USE)) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
            cir.setReturnValue(0);
        }
    }

    @Redirect(method = "cropHarvesting", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbultimine/RightClickHandlers;isHarvestable(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private static boolean researchlib$skipLockedCrop(BlockState state, ServerPlayer player) {
        if (!isHarvestable(state)) {
            return false;
        }
        if (state.getBlock() instanceof CropBlock
                && VanillaActionLocks.locked(player, new ResourceLocation(ResearchLib.MODID, "crop_harvest"))) {
            return false;
        }
        // Vanilla picks berry bushes by right-click without breaking them, so no break lock there.
        return state.getBlock() instanceof SweetBerryBushBlock || !ElementLockEventHandler.isBlockLockedFor(player,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()), BlockLockKind.BREAK);
    }
}
