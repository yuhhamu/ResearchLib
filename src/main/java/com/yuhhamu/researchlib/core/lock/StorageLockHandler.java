package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.mixin.StorageDrawersKeyringAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * Right-clicks on a storage block holding a locked upgrade or Storage Drawers key. The drawers and
 * controllers act on the held item inside their own {@code use}, so denying the item use alone does not
 * stop them.
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class StorageLockHandler {

    private static final String DRAWERS = "storagedrawers";
    private static final Set<String> STORAGE_MODS = Set.of(
            DRAWERS, "functionalstorage", "sophisticatedstorage", "sophisticatedbackpacks");

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!ResearchLibServerConfig.enableElementLock() || !(event.getEntity() instanceof ServerPlayer player)
                || !STORAGE_MODS.contains(namespace(ForgeRegistries.BLOCKS.getKey(
                        event.getLevel().getBlockState(event.getPos()).getBlock())))) {
            return;
        }
        // Drawers read the main hand even while the off hand is being processed.
        String message = refusal(player, event.getItemStack());
        if (message == null) {
            message = refusal(player, player.getMainHandItem());
        }
        if (message != null) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            player.displayClientMessage(Component.translatable(message), true);
        }
    }

    /** Whether {@code placer} may not yet use this Storage Drawers key; tells them if so. */
    public static boolean refuseKey(@Nullable LivingEntity placer, Item key) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(key);
        if (!(placer instanceof ServerPlayer player) || id == null
                || !ElementLockEventHandler.isItemLockedFor(player, id, ItemLockKind.USE)) {
            return false;
        }
        player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        return true;
    }

    @Nullable
    private static String refusal(ServerPlayer player, ItemStack held) {
        if (held.isEmpty() || held.getItem() instanceof BlockItem) {
            return null;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(held.getItem());
        if (!STORAGE_MODS.contains(namespace(id))) {
            return null;
        }
        if (InstallLock.isLockedFor(player, held)) {
            return "research_lib.element.locked_install";
        }
        if (!DRAWERS.equals(id.getNamespace())) {
            return null;
        }
        boolean locked = ElementLockEventHandler.isItemLockedFor(player, id, ItemLockKind.USE);
        // A keyring acts as the key it currently holds.
        if (!locked && held.getItem() instanceof StorageDrawersKeyringAccessor keyring) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(keyring.researchlib$key().getItem());
            locked = key != null && ElementLockEventHandler.isItemLockedFor(player, key, ItemLockKind.USE);
        }
        return locked ? "research_lib.element.locked_item" : null;
    }

    private static String namespace(@Nullable ResourceLocation id) {
        return id == null ? "" : id.getNamespace();
    }

    private StorageLockHandler() {
    }
}
