package com.yuhhamu.researchlib.core.lock;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** A Sophisticated Storage tier upgrade is refused by its install lock, and by its use lock on every path. */
public final class StorageTierUpgradeLock {

    public static boolean refuse(Player player, ItemStack stack) {
        if (InstallLock.isLockedFor(player, stack)) {
            InstallLock.notify(player);
            return true;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null && player instanceof ServerPlayer serverPlayer
                && ElementLockEventHandler.isItemLockedFor(serverPlayer, id, ItemLockKind.USE)) {
            serverPlayer.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
            return true;
        }
        return false;
    }

    private StorageTierUpgradeLock() {
    }
}
