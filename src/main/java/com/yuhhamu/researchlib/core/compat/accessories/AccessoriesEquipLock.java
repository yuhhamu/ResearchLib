package com.yuhhamu.researchlib.core.compat.accessories;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;

/**
 * The equip lock for Accessories slots, the counterpart of the Curios one: every few ticks a locked item
 * in an accessory slot goes back to the inventory. Cosmetic slots are left alone (no effect there).
 * Reflection on the public API ({@code AccessoriesCapability.getOptionally(entity).getContainers()},
 * {@code AccessoriesContainer#getAccessories()} is a vanilla {@link Container}), so there is no compile
 * dependency.
 */
public final class AccessoriesEquipLock {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHECK_INTERVAL_TICKS = 10;

    private static Method getOptionally;
    private static Method getContainers;
    private static Method getAccessories;
    private static boolean failureLogged;

    public static void register() {
        try {
            Class<?> capability = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
            getOptionally = capability.getMethod("getOptionally", LivingEntity.class);
            getContainers = capability.getMethod("getContainers");
            getAccessories = Class.forName("io.wispforest.accessories.api.AccessoriesContainer")
                    .getMethod("getAccessories");
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("research_lib: Accessories is installed but its API does not look the way "
                    + "ResearchLib expects; the equip lock does not cover accessory slots.", e);
            return;
        }
        MinecraftForge.EVENT_BUS.addListener(AccessoriesEquipLock::onPlayerTick);
    }

    private static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % CHECK_INTERVAL_TICKS != 0 || !ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        try {
            Optional<?> capability = (Optional<?>) getOptionally.invoke(null, player);
            if (capability.isEmpty()) {
                return;
            }
            boolean moved = false;
            for (Object slotGroup : ((Map<?, ?>) getContainers.invoke(capability.get())).values()) {
                Container equipped = (Container) getAccessories.invoke(slotGroup);
                for (int slot = 0; slot < equipped.getContainerSize(); slot++) {
                    ItemStack stack = equipped.getItem(slot);
                    if (stack.isEmpty() || !isLocked(player, stack)) {
                        continue;
                    }
                    ItemStack removed = stack.copy();
                    equipped.setItem(slot, ItemStack.EMPTY);
                    if (!player.getInventory().add(removed)) {
                        player.drop(removed, false);
                    }
                    moved = true;
                }
            }
            if (moved) {
                player.displayClientMessage(Component.translatable("research_lib.element.locked_equip"), true);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                LOGGER.error("research_lib: checking accessory slots failed. Logged once.", e);
            }
        }
    }

    private static boolean isLocked(ServerPlayer player, ItemStack stack) {
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return itemId != null && ElementLockEventHandler.isItemLockedFor(player, itemId, ItemLockKind.EQUIP);
    }

    private AccessoriesEquipLock() {
    }
}
