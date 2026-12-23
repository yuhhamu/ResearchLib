package com.yuhhamu.researchlib.core.compat.ironfurnaces;

import com.yuhhamu.researchlib.core.lock.BlockLockKind;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/** An upgrade kit is refused while the kit (use or install) or the resulting furnace (place) is locked. */
public final class IronFurnacesUpgradeLock {

    public static boolean deny(UseOnContext context, Block from, Block to) {
        if (!(context.getPlayer() instanceof ServerPlayer player)
                || !context.getLevel().getBlockState(context.getClickedPos()).is(from)) {
            return false;
        }
        if (InstallLock.isLockedFor(player, context.getItemInHand())) {
            InstallLock.notify(player);
            return true;
        }
        ResourceLocation kit = ForgeRegistries.ITEMS.getKey(context.getItemInHand().getItem());
        if (kit != null && ElementLockEventHandler.isItemLockedFor(player, kit, ItemLockKind.USE)) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
            return true;
        }
        ResourceLocation furnace = ForgeRegistries.BLOCKS.getKey(to);
        if (furnace != null && ElementLockEventHandler.isBlockLockedFor(player, furnace, BlockLockKind.PLACE)) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_block"), true);
            return true;
        }
        return false;
    }

    private IronFurnacesUpgradeLock() {
    }
}
