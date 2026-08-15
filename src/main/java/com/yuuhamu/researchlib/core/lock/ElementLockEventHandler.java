package com.yuuhamu.researchlib.core.lock;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * Enforces {@code research_lib:element} locks (design doc §14.3) by cancelling the three Forge
 * events §14.3 specifies, all confirmed {@code @Cancelable} via {@code javap} against the real
 * Forge 1.20.1-47.4.6 mapped jar (2026-08-15, same "no guessing external APIs" policy as every
 * other Mixin/event-hook in this project, §6.10/§12.5 etc.):
 *
 * <ul>
 *   <li>{@link EntityItemPickupEvent} (pickup) - distinct from the non-cancelable
 *       {@code PlayerEvent.ItemPickupEvent} this project's {@code core.trigger.PickupItemTrigger}
 *       already uses for progress detection (that one is a post-hoc notification fired only after
 *       the item has already entered the player's inventory, per {@code ItemEntity#playerTouch} -
 *       confirmed by its lack of any {@code @Cancelable}/{@code @Event.HasResult} annotation in the
 *       compiled class). {@code EntityItemPickupEvent} is instead the pre-pickup gate: {@code
 *       ForgeEventFactory#onItemPickup} constructs and posts it, and {@code ItemEntity#playerTouch}
 *       only proceeds with the pickup if it comes back un-cancelled - confirmed by decompiling
 *       {@code ForgeEventFactory#onItemPickup}'s bytecode directly.</li>
 *   <li>{@link BlockEvent.EntityPlaceEvent} (place) - fired for any entity placing a block; this
 *       handler only acts when {@link BlockEvent.EntityPlaceEvent#getEntity()} is a
 *       {@link ServerPlayer} (fail open for placement by other means, e.g. dispensers, matching this
 *       project's existing placer-scope-tracking precedent in
 *       {@code core.compat.vanilla.VanillaStationScopeRegistry}).</li>
 *   <li>{@link PlayerInteractEvent.RightClickItem} (use) - the generic "right-click to use this
 *       item" event (eating, drinking, activated items, etc.); deliberately narrower than also
 *       cancelling {@code RightClickBlock}, matching §14.3's "アイテム右クリック使用イベント相当の
 *       キャンセル" (singular) wording - using an item against a block is treated as the block's own
 *       interaction, not an "element lock" concern.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class ElementLockEventHandler {

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getItem().getItem();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return;
        }
        if (isLockedForPlayer(player, itemId, true)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Block block = event.getPlacedBlock().getBlock();
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(block);
        if (blockId == null) {
            return;
        }
        if (isLockedForPlayer(player, blockId, false)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_block"), true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        Player rawPlayer = event.getEntity();
        if (!(rawPlayer instanceof ServerPlayer player)) {
            return;
        }
        Item item = event.getItemStack().getItem();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(item);
        if (itemId == null) {
            return;
        }
        if (isLockedForPlayer(player, itemId, true)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    private static boolean isLockedForPlayer(ServerPlayer player, ResourceLocation id, boolean isItem) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return isItem ? ElementLockSupport.isItemLocked(overworld, scopeKey, id) : ElementLockSupport.isBlockLocked(overworld, scopeKey, id);
    }

    private ElementLockEventHandler() {
    }
}
