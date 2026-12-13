package com.yuhhamu.researchlib.core.compat.curios;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.event.CurioEquipEvent;

public final class CuriosEquipLock {

    private static final int CHECK_INTERVAL_TICKS = 10;

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(CuriosEquipLock::onEquip);
        MinecraftForge.EVENT_BUS.addListener(CuriosEquipLock::onPlayerTick);
    }

    private static void onEquip(CurioEquipEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isLocked(player, event.getStack())) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % CHECK_INTERVAL_TICKS != 0 || !ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        CuriosApi.getCuriosInventory(player).ifPresent(curios -> {
            IItemHandlerModifiable equipped = curios.getEquippedCurios();
            boolean moved = false;
            for (int slot = 0; slot < equipped.getSlots(); slot++) {
                ItemStack stack = equipped.getStackInSlot(slot);
                if (stack.isEmpty() || !isLocked(player, stack)) {
                    continue;
                }
                equipped.setStackInSlot(slot, ItemStack.EMPTY);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
                moved = true;
            }
            if (moved) {
                player.displayClientMessage(Component.translatable("research_lib.element.locked_equip"), true);
            }
        });
    }

    private static boolean isLocked(ServerPlayer player, ItemStack stack) {
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return itemId != null && ResearchElementIndex.isItemGated(ItemLockKind.EQUIP, itemId)
                && ElementLockEventHandler.isItemLockedFor(player, itemId, ItemLockKind.EQUIP);
    }

    private CuriosEquipLock() {
    }
}
