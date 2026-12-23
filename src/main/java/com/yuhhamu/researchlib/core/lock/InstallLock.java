package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

public final class InstallLock {

    public static boolean isLocked(ItemStack stack, @Nullable BlockEntity machine) {
        ResourceLocation itemId = gatedId(stack);
        if (itemId == null) {
            return false;
        }
        ServerPlayer player = GenericCraftGate.actingPlayer();
        if (player != null) {
            return ElementLockEventHandler.isItemLockedFor(player, itemId, ItemLockKind.INSTALL);
        }
        return machine != null && ElementLockSupport.isItemLockedFor(machine, itemId, ItemLockKind.INSTALL);
    }

    public static boolean isLockedFor(@Nullable Player player, ItemStack stack) {
        ResourceLocation itemId = gatedId(stack);
        return itemId != null && player instanceof ServerPlayer serverPlayer
                && ElementLockEventHandler.isItemLockedFor(serverPlayer, itemId, ItemLockKind.INSTALL);
    }

    /**
     * The same checks for a virtual id that stands for a variant or a tier of an item
     * ({@code apotheosis:gem/core/brawlers}). See {@link VariantIds}.
     */
    public static boolean isLocked(ResourceLocation id, @Nullable BlockEntity machine) {
        if (!ResearchLibServerConfig.enableElementLock() || !ResearchElementIndex.isItemGated(ItemLockKind.INSTALL, id)) {
            return false;
        }
        ServerPlayer player = GenericCraftGate.actingPlayer();
        if (player != null) {
            return ElementLockEventHandler.isItemLockedFor(player, id, ItemLockKind.INSTALL);
        }
        return machine != null && ElementLockSupport.isItemLockedFor(machine, id, ItemLockKind.INSTALL);
    }

    public static boolean isLockedFor(@Nullable Player player, ResourceLocation id) {
        return player instanceof ServerPlayer serverPlayer
                && ElementLockEventHandler.isItemLockedFor(serverPlayer, id, ItemLockKind.INSTALL);
    }

    public static void notify(@Nullable Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("research_lib.element.locked_install"), true);
        }
    }

    @Nullable
    private static ResourceLocation gatedId(ItemStack stack) {
        if (stack.isEmpty() || !ResearchLibServerConfig.enableElementLock()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return itemId != null && ResearchElementIndex.isItemGated(ItemLockKind.INSTALL, itemId) ? itemId : null;
    }

    private InstallLock() {
    }
}
