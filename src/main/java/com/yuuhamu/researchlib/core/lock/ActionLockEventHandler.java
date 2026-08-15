package com.yuuhamu.researchlib.core.lock;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Tier1 native implementation of the five built-in {@code research_lib:} action ids (design doc
 * §14.4), all confirmed {@code @Cancelable} via {@code javap} against the real Forge 1.20.1-47.4.6
 * mapped jar (2026-08-15). Each handler is a best-effort, narrowly-scoped heuristic for detecting
 * "this specific interaction is an instance of this action" - deliberately conservative (fail open
 * on ambiguity) rather than attempting exhaustive coverage of every mod's variant crops/breeding
 * items, matching this project's established pattern of narrow, well-defined trigger scopes (e.g.
 * {@code core.trigger.PickupItemTrigger}'s Javadoc).
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class ActionLockEventHandler {

    private static final ResourceLocation NETHER_PORTAL_CREATION = new ResourceLocation(ResearchLib.MODID, "nether_portal_creation");
    private static final ResourceLocation ANIMAL_BREEDING = new ResourceLocation(ResearchLib.MODID, "animal_breeding");
    private static final ResourceLocation CROP_PLANTING = new ResourceLocation(ResearchLib.MODID, "crop_planting");
    private static final ResourceLocation CROP_HARVEST = new ResourceLocation(ResearchLib.MODID, "crop_harvest");
    private static final ResourceLocation BONEMEAL_USE = new ResourceLocation(ResearchLib.MODID, "bonemeal_use");

    /**
     * {@code BlockEvent.PortalSpawnEvent} carries no player/entity reference at all (confirmed via
     * {@code javap}: its only fields are the {@code LevelAccessor}/{@code BlockPos}/
     * {@code BlockState}/{@code PortalShape}, inherited {@code BlockEvent} fields aside) - unlike
     * every other action here, there is no way to attribute this specific event to the player who
     * lit the portal. This handler therefore checks the server-wide scope key directly
     * ({@link DefaultScopeResolver#SERVER_WIDE_KEY}) rather than resolving a per-player scope,
     * which is exactly correct under the default config ({@code per_player_scope=false}, §6.5's
     * documented default) but is a known imprecise approximation when per-player scope or FTB Teams
     * scoping is active (a portal lit by one player may be wrongly allowed/blocked based on a
     * different scope's state). No better hook was found without deeper Mixin work into the vanilla
     * portal-lighting call chain, left as a documented limitation rather than guessed at further.
     */
    @SubscribeEvent
    public static void onPortalSpawn(BlockEvent.PortalSpawnEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        // event.getLevel() returns whichever dimension the portal is spawning in (overworld or
        // nether) - progress/lock data is always anchored to the overworld ServerLevel throughout
        // this codebase (see e.g. AE2CraftGate, VanillaRecipeLockSync), so resolve that explicitly
        // rather than assuming the event's own level already is the overworld.
        if (!(event.getLevel() instanceof ServerLevel eventLevel)) {
            return;
        }
        ServerLevel overworld = eventLevel.getServer().overworld();
        if (ActionLockSupport.isActionLocked(overworld, DefaultScopeResolver.SERVER_WIDE_KEY, NETHER_PORTAL_CREATION)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onAnimalBreeding(PlayerInteractEvent.EntityInteract event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Entity target = event.getTarget();
        if (!(target instanceof Animal animal)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!animal.isFood(stack)) {
            return;
        }
        if (isLockedForPlayer(player, ANIMAL_BREEDING)) {
            event.setCanceled(true);
            notify(player);
        }
    }

    /**
     * Narrowly scoped to {@link CropBlock} (wheat/carrot/potato/beetroot in vanilla) to match §14.4's
     * "作物の植え付け" wording precisely - pumpkin/melon stems ({@code StemBlock}) and nether wart
     * ({@code NetherWartBlock}) do not extend {@link CropBlock} and are intentionally out of scope
     * for this built-in action (a modpack wanting those covered can use Tier2/KubeJS instead).
     */
    @SubscribeEvent
    public static void onCropPlanting(PlayerInteractEvent.RightClickBlock event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        Player rawPlayer = event.getEntity();
        if (!(rawPlayer instanceof ServerPlayer player)) {
            return;
        }
        Item item = event.getItemStack().getItem();
        if (!(item instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof CropBlock)) {
            return;
        }
        if (isLockedForPlayer(player, CROP_PLANTING)) {
            event.setCanceled(true);
            notify(player);
        }
    }

    /** Only cancels breaking a {@link CropBlock} that is already at its maximum (mature) age. */
    @SubscribeEvent
    public static void onCropHarvest(BlockEvent.BreakEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        Player rawPlayer = event.getPlayer();
        if (!(rawPlayer instanceof ServerPlayer player)) {
            return;
        }
        BlockState state = event.getState();
        if (!(state.getBlock() instanceof CropBlock cropBlock)) {
            return;
        }
        int age = state.getValue(CropBlock.AGE);
        if (age < cropBlock.getMaxAge()) {
            return;
        }
        if (isLockedForPlayer(player, CROP_HARVEST)) {
            event.setCanceled(true);
            notify(player);
        }
    }

    @SubscribeEvent
    public static void onBonemealUse(BonemealEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (isLockedForPlayer(player, BONEMEAL_USE)) {
            event.setResult(Event.Result.DENY);
            notify(player);
        }
    }

    private static boolean isLockedForPlayer(ServerPlayer player, ResourceLocation actionId) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        return ActionLockSupport.isActionLocked(overworld, scopeKey, actionId);
    }

    private static void notify(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("research_lib.action.locked"), true);
    }

    private ActionLockEventHandler() {
    }
}
