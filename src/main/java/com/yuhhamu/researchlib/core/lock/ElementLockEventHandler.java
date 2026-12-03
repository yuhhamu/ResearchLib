package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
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

    /**
     * §81 (2026-10-31): {@link EntityItemPickupEvent} をキャンセルしてもアイテムは地面に残るので、
     * {@code ItemEntity#playerTouch} が接触中<b>毎tick</b>発火する。そのためアクションバーの
     * メッセージが点滅し続け、進捗ストア参照({@link #isLockedForPlayer})も毎tick走っていた。
     * (プレイヤー, アイテムID)ごとにこのクールダウンを置き、直近にロックと判定した組み合わせは
     * 進捗を引き直さずそのままキャンセルし、メッセージも出さない。
     *
     * <p>副作用として、研究を解禁しても最大 {@value #PICKUP_COOLDOWN_TICKS} tick(2秒)は
     * そのアイテムを拾えない。許容できる代償と判断した(拾い直すだけで解決する)。</p>
     */
    private static final int PICKUP_COOLDOWN_TICKS = 40;

    /** player UUID -> (item id -> そのアイテムを最後にロック判定したゲーム内tick)。 */
    private static final Map<UUID, Map<ResourceLocation, Long>> PICKUP_BLOCK_COOLDOWNS = new HashMap<>();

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
        // §81: クールダウン中なら進捗を見ずにキャンセルだけする(メッセージも出さない)。
        if (isWithinPickupCooldown(player, itemId)) {
            event.setCanceled(true);
            return;
        }
        if (isLockedForPlayer(player, itemId, true)) {
            event.setCanceled(true);
            markPickupBlocked(player, itemId);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    private static boolean isWithinPickupCooldown(ServerPlayer player, ResourceLocation itemId) {
        Map<ResourceLocation, Long> perItem = PICKUP_BLOCK_COOLDOWNS.get(player.getUUID());
        if (perItem == null) {
            return false;
        }
        Long last = perItem.get(itemId);
        return last != null && player.level().getGameTime() - last < PICKUP_COOLDOWN_TICKS;
    }

    private static void markPickupBlocked(ServerPlayer player, ResourceLocation itemId) {
        long now = player.level().getGameTime();
        PICKUP_BLOCK_COOLDOWNS.computeIfAbsent(player.getUUID(), key -> new HashMap<>()).put(itemId, now);
        // 期限切れエントリの掃除。ロックされたアイテムの種類も同時接続数も常識的な範囲なので、
        // 書き込み時に線形に掃除するだけで十分(専用のtickハンドラは置かない)。
        PICKUP_BLOCK_COOLDOWNS.values().forEach(map ->
                map.values().removeIf(tick -> now - tick >= PICKUP_COOLDOWN_TICKS));
        PICKUP_BLOCK_COOLDOWNS.values().removeIf(Map::isEmpty);
    }

    /** §81: ログアウトしたプレイヤーの分は残しておく意味がない。 */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PICKUP_BLOCK_COOLDOWNS.remove(event.getEntity().getUUID());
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
