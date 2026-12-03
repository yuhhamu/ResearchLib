package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

/**
 * §90 (2026-12-03, ユーザー要望「1を行ってください」= 同梱ツリーの行動ロック37種をResearchLib側で実装):
 * the native gates for the {@code research_lib:} action ids the bundled {@code vanilla_progress}
 * tree uses. Before §90 only the five §14.4 ids were enforced; these 37 were Tier2 (KubeJS) ids that
 * nothing checked, so the nodes locked nothing at all.
 *
 * <p>Every handler first asks {@link ResearchActionIndex#isActionGated} (one set lookup) and does
 * nothing for an id no enabled node locks, so a pack that removes these nodes pays nothing. A
 * blocked player gets the §62 action-bar line naming the research that unlocks it. The mixins
 * {@code EnchantmentMenuMixin}, {@code LoomMenuMixin}, {@code CraftingMenuMixin},
 * {@code PiglinAiMixin} and {@code VibrationListenerMixin}/{@code EntitySteppingMixin} cover the
 * cases no Forge event reaches; they call {@link #locked} / {@link #lockedFor} here.</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class VanillaActionLocks {

    // ---- structure loot (chests/barrels of the structure cannot be opened or broken)
    public static final ResourceLocation ANCIENT_CITY = id("ancient_city_navigation");
    public static final ResourceLocation END_CITY = id("end_city_raid");
    public static final ResourceLocation FORTRESS = id("nether_fortress_raid");
    public static final ResourceLocation MANSION = id("woodland_mansion_raid");
    public static final ResourceLocation SHIPWRECK = id("shipwreck_exploration");
    public static final ResourceLocation BURIED_TREASURE = id("treasure_map_hunting");
    public static final ResourceLocation OCEAN_MONUMENT = id("ocean_monument_raid");
    public static final ResourceLocation DEEP_DARK = id("deep_dark_exploration");
    // ---- drops / pickup
    public static final ResourceLocation BLAZE_ROD = id("blaze_hunting");
    public static final ResourceLocation WITHER_SKULL = id("wither_skull_collection");
    public static final ResourceLocation ECHO_SHARD = id("echo_shard_collection");
    // ---- creatures
    public static final ResourceLocation VILLAGER_TRADING = id("villager_trading");
    public static final ResourceLocation WOLF_TAMING = id("wolf_taming");
    public static final ResourceLocation HORSE_TAMING = id("horse_taming");
    public static final ResourceLocation SHEEP_SHEARING = id("sheep_shearing");
    public static final ResourceLocation DOLPHIN_FEEDING = id("dolphin_favorite_item");
    public static final ResourceLocation LLAMA_LEAD = id("llama_caravan_use");
    public static final ResourceLocation PIGLIN_BARTERING = id("piglin_bartering");
    public static final ResourceLocation PUMPKIN_CARVING = id("pumpkin_carving");
    // ---- planting
    public static final ResourceLocation NETHER_WART = id("nether_wart_farming");
    public static final ResourceLocation CHORUS = id("chorus_fruit_farming");
    public static final ResourceLocation CORAL = id("coral_block_transport");
    // ---- enchanting / workstations
    public static final ResourceLocation WEAPON_ENCHANTING = id("weapon_enchanting");
    public static final ResourceLocation TOOL_ENCHANTING = id("tool_enchanting");
    public static final ResourceLocation ARMOR_ENCHANTING = id("armor_enchanting");
    public static final ResourceLocation ANVIL_REPAIR = id("anvil_advanced_repair");
    public static final ResourceLocation GRINDSTONE = id("curse_removal");
    public static final ResourceLocation BANNER_PATTERN = id("banner_pattern_collection");
    public static final ResourceLocation SHIELD_DECORATION = id("heraldic_shield_display");
    // ---- combat / movement
    public static final ResourceLocation SHIELD_BLOCKING = id("shield_blocking");
    public static final ResourceLocation ELYTRA = id("elytra_flight");
    public static final ResourceLocation TOTEM = id("totem_of_undying_use");
    public static final ResourceLocation SNEAK_SILENT = id("warden_evasion");
    // ---- the End
    public static final ResourceLocation ENDER_EYE = id("end_portal_stronghold_search");
    public static final ResourceLocation END_TRAVEL = id("ender_dragon_battle_prep");
    public static final ResourceLocation DRAGON_ATTACK = id("ender_dragon_slaying");

    /** persistentData key on a tossed piglin-currency item: who threw it (for {@code PiglinAiMixin}). */
    public static final String THROWER_KEY = "research_lib_thrower";

    private record StructureLoot(ResourceLocation action, List<ResourceKey<Structure>> structures) {
    }

    private static final List<StructureLoot> STRUCTURE_LOOT = List.of(
            new StructureLoot(ANCIENT_CITY, List.of(BuiltinStructures.ANCIENT_CITY)),
            new StructureLoot(END_CITY, List.of(BuiltinStructures.END_CITY)),
            new StructureLoot(FORTRESS, List.of(BuiltinStructures.FORTRESS)),
            new StructureLoot(MANSION, List.of(BuiltinStructures.WOODLAND_MANSION)),
            new StructureLoot(SHIPWRECK, List.of(BuiltinStructures.SHIPWRECK, BuiltinStructures.SHIPWRECK_BEACHED)),
            new StructureLoot(BURIED_TREASURE, List.of(BuiltinStructures.BURIED_TREASURE)));

    private VanillaActionLocks() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(ResearchLib.MODID, path);
    }

    // ------------------------------------------------------------------ shared checks

    private static boolean enabled(ResourceLocation action) {
        return ResearchLibServerConfig.enableActionLock() && ResearchActionIndex.isActionGated(action);
    }

    /** Locked for this player? Tells the player which research unlocks it when it is. */
    public static boolean locked(ServerPlayer player, ResourceLocation action) {
        if (!enabled(action)) {
            return false;
        }
        ServerLevel overworld = player.getServer().overworld();
        if (player instanceof FakePlayer) {
            // §99: a fake player is an unknown actor.
            return ActionLockSupport.isActionLocked(overworld, ResearchScopeResolver.get().scopeForUnknownActor().orElse(null), action);
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        if (!ActionLockSupport.isActionLocked(overworld, scopeKey, action)) {
            return false;
        }
        player.displayClientMessage(ActionLockSupport.lockedMessage(overworld, scopeKey, action), true);
        return true;
    }

    /** Locked for the player with this UUID (who may be offline); silent. {@code null} = unknown actor (§99). */
    public static boolean lockedFor(ServerLevel anyLevel, UUID playerId, ResourceLocation action) {
        if (!enabled(action)) {
            return false;
        }
        ServerLevel overworld = anyLevel.getServer().overworld();
        UUID scopeKey = playerId == null ? ResearchScopeResolver.get().scopeForUnknownActor().orElse(null)
                : ResearchScopeResolver.get().resolveScopeKeyForPlayer(playerId);
        return ActionLockSupport.isActionLocked(overworld, scopeKey, action);
    }

    /** Which of the three enchanting actions covers {@code stack}; {@code null} for books and the rest. */
    public static ResourceLocation enchantingAction(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof ArmorItem || item instanceof ElytraItem || item instanceof ShieldItem) {
            return ARMOR_ENCHANTING;
        }
        if (item instanceof SwordItem || item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem) {
            return WEAPON_ENCHANTING;
        }
        if (item instanceof DiggerItem || item instanceof FishingRodItem || item instanceof ShearsItem
                || item instanceof FlintAndSteelItem) {
            return TOOL_ENCHANTING;
        }
        return null;
    }

    private static boolean inStructure(ServerLevel level, BlockPos pos, List<ResourceKey<Structure>> keys) {
        for (ResourceKey<Structure> key : keys) {
            if (level.structureManager().getStructureWithPieceAt(pos, key).isValid()) {
                return true;
            }
        }
        return false;
    }

    /** The structure-loot action that guards a loot container at {@code pos}, or {@code null}. */
    private static ResourceLocation structureLootAction(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof RandomizableContainerBlockEntity)) {
            return null;
        }
        for (StructureLoot loot : STRUCTURE_LOOT) {
            if (enabled(loot.action()) && inStructure(level, pos, loot.structures())) {
                return loot.action();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ blocks: right click

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = event.getItemStack();

        ResourceLocation loot = structureLootAction(level, pos);
        if (loot != null && locked(player, loot)) {
            event.setCanceled(true);
            return;
        }
        if (state.is(Blocks.PUMPKIN) && stack.canPerformAction(ToolActions.SHEARS_CARVE) && locked(player, PUMPKIN_CARVING)) {
            event.setCanceled(true);
            return;
        }
        if (state.is(Blocks.GRINDSTONE) && !player.isSecondaryUseActive() && locked(player, GRINDSTONE)) {
            event.setCanceled(true);
            return;
        }
        if (state.is(Blocks.END_PORTAL_FRAME) && stack.is(Items.ENDER_EYE) && locked(player, ENDER_EYE)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getItemStack().is(Items.ENDER_EYE)
                && locked(player, ENDER_EYE)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ blocks: break / place

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        ResourceLocation loot = structureLootAction(level, pos);
        if (loot != null && locked(player, loot)) {
            event.setCanceled(true); // breaking a loot chest would spill the loot
            return;
        }
        if (enabled(OCEAN_MONUMENT) && inStructure(level, pos, List.of(BuiltinStructures.OCEAN_MONUMENT))
                && locked(player, OCEAN_MONUMENT)) {
            event.setCanceled(true);
            return;
        }
        if (enabled(DEEP_DARK) && level.getBiome(pos).is(Biomes.DEEP_DARK) && locked(player, DEEP_DARK)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        BlockState placed = event.getPlacedBlock();
        Block block = placed.getBlock();
        ResourceLocation action = null;
        if (block == Blocks.NETHER_WART) {
            action = NETHER_WART;
        } else if (block == Blocks.CHORUS_FLOWER) {
            action = CHORUS;
        } else if (isCoral(placed)) {
            action = CORAL;
        }
        if (action != null && locked(player, action)) {
            event.setCanceled(true);
        }
    }

    private static boolean isCoral(BlockState state) {
        if (state.is(BlockTags.CORAL_BLOCKS) || state.is(BlockTags.CORALS) || state.is(BlockTags.WALL_CORALS)) {
            return true;
        }
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return key != null && "minecraft".equals(key.getNamespace()) && key.getPath().contains("coral"); // dead corals
    }

    // ------------------------------------------------------------------ creatures

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Entity target = event.getTarget();
        ItemStack stack = event.getItemStack();
        ResourceLocation action = null;
        if (target instanceof AbstractVillager && !stack.is(Items.NAME_TAG)) {
            action = VILLAGER_TRADING;
        } else if (target instanceof Wolf wolf && !wolf.isTame() && stack.is(Items.BONE)) {
            action = WOLF_TAMING; // stops the bone being eaten for nothing (AnimalTameEvent below is the real gate)
        } else if (target instanceof Sheep && stack.canPerformAction(ToolActions.SHEARS_HARVEST)) {
            action = SHEEP_SHEARING;
        } else if (target instanceof Dolphin && stack.is(ItemTags.FISHES)) {
            action = DOLPHIN_FEEDING;
        } else if (target instanceof Llama && stack.is(Items.LEAD)) {
            action = LLAMA_LEAD;
        } else if (target instanceof Piglin && stack.isPiglinCurrency()) {
            action = PIGLIN_BARTERING;
        }
        if (action != null && locked(player, action)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (!(event.getTamer() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation action = null;
        if (event.getAnimal() instanceof Wolf) {
            action = WOLF_TAMING;
        } else if (event.getAnimal() instanceof AbstractHorse && !(event.getAnimal() instanceof Llama)) {
            action = HORSE_TAMING;
        }
        if (action != null && locked(player, action)) {
            event.setCanceled(true);
        }
    }

    /**
     * Remembers who threw an item: {@code PiglinAiMixin} refuses piglin currency per player, and
     * §98 AE2 in-world transforms ({@code AE2Machines}) use the thrower's research.
     */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        event.getEntity().getPersistentData().putUUID(THROWER_KEY, event.getPlayer().getUUID());
    }

    // ------------------------------------------------------------------ drops / pickup

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Item item;
        ResourceLocation action;
        if (event.getEntity() instanceof Blaze) {
            item = Items.BLAZE_ROD;
            action = BLAZE_ROD;
        } else if (event.getEntity() instanceof WitherSkeleton) {
            item = Items.WITHER_SKELETON_SKULL;
            action = WITHER_SKULL;
        } else {
            return;
        }
        if (event.getDrops().stream().anyMatch(e -> e.getItem().is(item)) && locked(player, action)) {
            event.getDrops().removeIf(e -> e.getItem().is(item));
        }
    }

    @SubscribeEvent
    public static void onPickup(EntityItemPickupEvent event) {
        if (event.getItem().getItem().is(Items.ECHO_SHARD) && event.getEntity() instanceof ServerPlayer player
                && locked(player, ECHO_SHARD)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ anvil

    /** Enchanted book onto gear: the gear's enchanting action. Repair / combine / rename: the anvil action. */
    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (right.is(Items.ENCHANTED_BOOK)) {
            ResourceLocation action = enchantingAction(left);
            if (action != null && locked(player, action)) {
                event.setCanceled(true);
                return;
            }
        } else if (!right.isEmpty() && locked(player, ANVIL_REPAIR)) {
            event.setCanceled(true);
            return;
        }
        String name = event.getName();
        boolean rename = name == null || name.isBlank()
                ? left.hasCustomHoverName()
                : !name.equals(left.getHoverName().getString());
        if (rename && locked(player, ANVIL_REPAIR)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ combat / movement

    @SubscribeEvent
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getItem().canPerformAction(ToolActions.SHIELD_BLOCK)
                && locked(player, SHIELD_BLOCKING)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.isFallFlying() && locked(player, ELYTRA)) {
            player.stopFallFlying();
        }
    }

    @SubscribeEvent
    public static void onTotem(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && locked(player, TOTEM)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ the End

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (event.getDimension() == Level.END && event.getEntity() instanceof ServerPlayer player
                && player.level().dimension() != Level.END && locked(player, END_TRAVEL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof EnderDragon && event.getSource().getEntity() instanceof ServerPlayer player
                && locked(player, DRAGON_ATTACK)) {
            event.setCanceled(true);
        }
    }
}
