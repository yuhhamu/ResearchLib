package com.yuhhamu.researchlib.core.compat.immersiveengineering;

import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import com.yuhhamu.researchlib.core.lock.BlockLockKind;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

public final class IEMultiblockFormLock {

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(IEMultiblockFormLock::onForm);
    }

    private static void onForm(MultiblockHandler.MultiblockFormEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Block block = event.getMultiblock().getBlock();
        if (block == null || block == Blocks.AIR) {
            return;
        }
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(block);
        if (blockId != null && ElementLockEventHandler.isBlockLockedFor(player, blockId, BlockLockKind.PLACE)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_block"), true);
        }
    }

    private IEMultiblockFormLock() {
    }
}
