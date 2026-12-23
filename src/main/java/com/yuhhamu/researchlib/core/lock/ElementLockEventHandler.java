package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.apotheosis.ApothItems;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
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
     * メッセージが点滅し続け、進捗ストア参照({@link #isItemLocked})も毎tick走っていた。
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
        ResourceLocation rarityId = ApothItems.affixRarityId(stack);
        if (isWithinPickupCooldown(player, itemId) || isWithinPickupCooldown(player, rarityId)) {
            event.setCanceled(true);
            return;
        }
        ResourceLocation lockedId = isItemLocked(player, itemId, ItemLockKind.PICKUP) ? itemId
                : isItemLocked(player, rarityId, ItemLockKind.PICKUP) ? rarityId : null;
        if (lockedId != null) {
            event.setCanceled(true);
            markPickupBlocked(player, lockedId);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    private static boolean isWithinPickupCooldown(ServerPlayer player, ResourceLocation itemId) {
        Map<ResourceLocation, Long> perItem = PICKUP_BLOCK_COOLDOWNS.get(player.getUUID());
        if (perItem == null) {
            return false;
        }
        Long last = perItem.get(itemId);
        return itemId != null && last != null && player.level().getGameTime() - last < PICKUP_COOLDOWN_TICKS;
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
        if (isBlockLocked(player, blockId, BlockLockKind.PLACE)) {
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
        ItemStack stack = event.getItemStack();
        if (isStackLocked(player, stack, ItemLockKind.USE)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        } else if (Mob.getEquipmentSlotForItem(stack).getType() == EquipmentSlot.Type.ARMOR
                && isStackLocked(player, stack, ItemLockKind.EQUIP)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_equip"), true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean mainHand = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND;
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(event.getLevel().getBlockState(event.getPos()).getBlock());
        if (blockId != null && isBlockLocked(player, blockId, BlockLockKind.USE)) {
            event.setUseBlock(Event.Result.DENY);
            if (mainHand) {
                player.displayClientMessage(Component.translatable("research_lib.element.locked_block_use"), true);
            }
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || stack.getItem() instanceof BlockItem) {
            return;
        }
        if (isStackLocked(player, stack, ItemLockKind.USE)) {
            event.setUseItem(Event.Result.DENY);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        BlockState state = event.getState();
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (blockId != null && isBlockLocked(player, blockId, BlockLockKind.BREAK)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_block_break"), true);
            return;
        }
        ItemStack tool = player.getMainHandItem();
        if (isToolFor(tool, state) && isStackLocked(player, tool, ItemLockKind.TOOL)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_tool"), true);
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        if (isWeapon(weapon) && isStackLocked(player, weapon, ItemLockKind.TOOL)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("research_lib.element.locked_tool"), true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % EQUIP_CHECK_INTERVAL_TICKS != 0
                || !ResearchLibServerConfig.enableElementLock()) {
            return;
        }
        boolean moved = false;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HAND && slot != EquipmentSlot.OFFHAND) {
                continue;
            }
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (slot == EquipmentSlot.OFFHAND && Mob.getEquipmentSlotForItem(stack) != EquipmentSlot.OFFHAND) {
                continue;
            }
            if (!isStackLocked(player, stack, ItemLockKind.EQUIP)) {
                continue;
            }
            player.setItemSlot(slot, ItemStack.EMPTY);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            moved = true;
        }
        if (moved) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_equip"), true);
        }
    }

    private static final int EQUIP_CHECK_INTERVAL_TICKS = 10;

    private static boolean isWeapon(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE);
    }

    private static boolean isToolFor(ItemStack stack, BlockState state) {
        return !stack.isEmpty() && (stack.getDestroySpeed(state) > 1.0F || stack.isCorrectToolForDrops(state));
    }

    public static boolean isItemLockedFor(ServerPlayer player, ResourceLocation itemId, ItemLockKind kind) {
        return ResearchLibServerConfig.enableElementLock() && isItemLocked(player, itemId, kind);
    }

    public static boolean isStackLockedFor(ServerPlayer player, ItemStack stack, ItemLockKind kind) {
        return ResearchLibServerConfig.enableElementLock() && isStackLocked(player, stack, kind);
    }

    /** The item id, or the Apotheosis rarity of affixed gear. */
    private static boolean isStackLocked(ServerPlayer player, ItemStack stack, ItemLockKind kind) {
        return isItemLocked(player, ForgeRegistries.ITEMS.getKey(stack.getItem()), kind)
                || isItemLocked(player, ApothItems.affixRarityId(stack), kind);
    }

    private static boolean isItemLocked(ServerPlayer player, ResourceLocation itemId, ItemLockKind kind) {
        if (itemId == null || !ResearchElementIndex.isItemGated(kind, itemId)) {
            return false;
        }
        ServerLevel overworld = player.getServer().overworld();
        return ElementLockSupport.isItemLocked(overworld, scopeOf(player), itemId, kind);
    }

    public static boolean isBlockLockedFor(ServerPlayer player, ResourceLocation blockId, BlockLockKind kind) {
        return ResearchLibServerConfig.enableElementLock() && isBlockLocked(player, blockId, kind);
    }

    private static boolean isBlockLocked(ServerPlayer player, ResourceLocation blockId, BlockLockKind kind) {
        if (!ResearchElementIndex.isBlockGated(kind, blockId)) {
            return false;
        }
        ServerLevel overworld = player.getServer().overworld();
        return ElementLockSupport.isBlockLocked(overworld, scopeOf(player), blockId, kind);
    }

    @Nullable
    private static UUID scopeOf(ServerPlayer player) {
        return player instanceof FakePlayer
                ? GenericCraftGate.scopeForFakePlayer(player)
                : ResearchScopeResolver.get().resolveScopeKey(player);
    }

    private ElementLockEventHandler() {
    }
}
