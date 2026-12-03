package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.common.util.FakePlayer;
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
     * §91 (2026-12-03, ユーザー要望「ネザーポータルのロックはネザーポータルの作成自体はできるが移動できない
     * としてください」): {@code nether_portal_creation} no longer stops the portal from being lit - it
     * stops a player from <em>travelling</em> to the Nether. The id stays the same for data
     * compatibility; its display name is now 「ネザーへの移動」.
     *
     * <p>Before §91 this cancelled {@code BlockEvent.PortalSpawnEvent}, which carries no player, so it
     * had to judge the server-wide scope and could not tell anyone why the portal did not light.
     * The travel event has the player: their own scope decides, and they get the §62 notice. Only
     * travel <em>into</em> the Nether is refused - a player who got there some other way can always
     * walk back through the portal. Non-player entities are not affected.</p>
     */
    @SubscribeEvent
    public static void onTravelToNether(EntityTravelToDimensionEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        if (event.getDimension() != Level.NETHER || !(event.getEntity() instanceof ServerPlayer player)
                || player.level().dimension() == Level.NETHER) {
            return;
        }
        if (lockedAndNotified(player, NETHER_PORTAL_CREATION)) {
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
        if (lockedAndNotified(player, ANIMAL_BREEDING)) {
            event.setCanceled(true);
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
        if (lockedAndNotified(player, CROP_PLANTING)) {
            event.setCanceled(true);
        }
    }

    /**
     * Cancels breaking a mature {@link CropBlock}, and (§63) breaking the {@link FarmBlock} farmland
     * directly underneath one.
     *
     * <p>§63 (2026-09-08, user request "収穫判定のブロックは農地を破壊して収穫するという行動も
     * ブロックするようにしてください"): breaking farmland makes the crop above it pop off and drop its
     * loot, so a player who could not break the wheat itself could simply break the dirt under it and
     * collect the same items - the action lock had a hole exactly the width of one block. Both routes
     * now go through the same {@code crop_harvest} action id, and therefore produce the same §62
     * message naming the node that would unlock harvesting.</p>
     *
     * <p>Maturity is still the trigger in both cases: breaking farmland under a seedling stays legal,
     * matching the existing "only a finished crop counts as harvesting" rule. Maturity is read via
     * {@link CropBlock#isMaxAge(BlockState)} rather than {@code state.getValue(CropBlock.AGE)}, which
     * §52.4 found throws for beetroots ({@code BeetrootBlock} overrides {@code getAgeProperty()} to
     * {@code AGE_3}); the same §53 correction applies to the new farmland path. {@code
     * BlockEvent#getLevel()Lnet/minecraft/world/level/LevelAccessor;} and {@code #getPos()} were
     * confirmed present on Forge 1.20.1-47.4.6 with {@code diagnostics_verifyMixinTarget}, as was the
     * existence of {@code net.minecraft.world.level.block.FarmBlock}.</p>
     */
    @SubscribeEvent
    public static void onCropHarvest(BlockEvent.BreakEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        Player rawPlayer = event.getPlayer();
        if (!(rawPlayer instanceof ServerPlayer player)) {
            return;
        }
        if (!isCropHarvestBreak(event.getLevel(), event.getPos(), event.getState())) {
            return;
        }
        if (lockedAndNotified(player, CROP_HARVEST)) {
            event.setCanceled(true);
        }
    }

    /**
     * §63: true when breaking {@code state} at {@code pos} would harvest a fully-grown crop - either
     * because it <em>is</em> that crop, or because it is the farmland carrying one (which drops the
     * crop as a side effect). Reads at most one extra block state, and only for farmland.
     */
    private static boolean isCropHarvestBreak(LevelAccessor level, BlockPos pos, BlockState state) {
        if (isMatureCrop(state)) {
            return true;
        }
        return state.getBlock() instanceof FarmBlock && isMatureCrop(level.getBlockState(pos.above()));
    }

    private static boolean isMatureCrop(BlockState state) {
        return state.getBlock() instanceof CropBlock cropBlock && cropBlock.isMaxAge(state);
    }

    /**
     * §64: closes the trampling route into {@code crop_harvest}. Falling onto farmland turns it back
     * into dirt ({@link FarmBlock#fallOn}), which makes the crop standing on it pop off and drop its
     * loot - the exact same yield the §63 farmland-break route produced, obtained without ever
     * breaking a block.
     *
     * <p>§63 recorded that blocking this "would need a Mixin because {@code fallOn} has no cancelable
     * Forge event". That was wrong: Forge patches {@code FarmBlock#fallOn} to call {@code
     * ForgeHooks#onFarmlandTrample(Level, BlockPos, BlockState, float, Entity)Z}, which posts
     * {@code BlockEvent.FarmlandTrampleEvent} and turns the soil only when the post returns false.
     * The event class, its {@code @Cancelable} annotation ({@code RuntimeVisibleAnnotations:
     * Lnet/minecraftforge/eventbus/api/Cancelable;}), its constructor
     * {@code (Level, BlockPos, BlockState, float, Entity)V} and its {@code getEntity()} /
     * {@code getFallDistance()} getters were all read straight out of
     * {@code forge-1.20.1-47.4.6_mapped_official_1.20.1-recomp.jar} with {@code javap -p -v} (plus
     * {@code diagnostics_verifyMixinTarget} for {@code FarmBlock#fallOn} and
     * {@code ForgeHooks#onFarmlandTrample}). No Mixin is involved. It is posted on the normal
     * {@code MinecraftForge.EVENT_BUS}, so this class's existing
     * {@code @Mod.EventBusSubscriber(modid = ...)} (default {@code Bus.FORGE}) picks it up unchanged.
     *
     * <p><b>Do not use {@code event.getState()} here.</b> Forge passes {@code
     * Blocks.DIRT.defaultBlockState()} - the state the farmland is about to become, not the farmland
     * itself - so the maturity check reads {@code pos.above()} off the level directly, exactly like
     * {@link #isCropHarvestBreak}'s farmland branch. Trampling an empty field or one growing
     * seedlings stays legal: only the mature-crop case is a harvesting loophole.</p>
     *
     * <p><b>Non-player entities:</b> mobs, and anything else that falls, trample farmland too. When
     * the entity is a {@link ServerPlayer} this resolves that player's scope and shows the §62
     * message, like every other action here. Otherwise there is no player to attribute the trample
     * to or notify, so - exactly as the pre-§91 portal lock did for {@code PortalSpawnEvent} - the
     * server-wide scope key ({@link DefaultScopeResolver#SERVER_WIDE_KEY}) is checked and the event
     * is cancelled silently. Ignoring non-player trampling instead would leave the lock trivially
     * bypassable by luring or dropping a mob onto the field, which defeats the point of the lock;
     * under the default {@code per_player_scope=false} (§6.5) the server-wide key is the exactly
     * correct scope anyway, and when per-player scope is active this is the same documented
     * approximation §14.4/§62 already accept for portal spawning.</p>
     */
    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        // ForgeHooks#onFarmlandTrample is guarded by !level.isClientSide, so this is always a
        // ServerLevel in practice; the pattern match keeps the getServer() call below honest.
        if (!(event.getLevel() instanceof ServerLevel eventLevel)) {
            return;
        }
        if (!isMatureCrop(eventLevel.getBlockState(event.getPos().above()))) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            if (lockedAndNotified(player, CROP_HARVEST)) {
                event.setCanceled(true);
            }
            return;
        }
        ServerLevel overworld = eventLevel.getServer().overworld();
        // §99: no player = unknown actor.
        if (ActionLockSupport.isActionLocked(overworld, ResearchScopeResolver.get().scopeForUnknownActor().orElse(null), CROP_HARVEST)) {
            event.setCanceled(true);
        }
    }

    /**
     * §52 (2026-09-08) fix: {@code BonemealEvent} <b>is</b> {@code @Cancelable} in Forge
     * 1.20.1-47.4.6, and {@code ForgeEventFactory#onApplyBonemeal} only honours cancellation
     * ({@code post()} → {@code -1} → {@code BoneMealItem#applyBonemeal} returns {@code false}) or
     * {@code Result.ALLOW}; {@code Result.DENY} is never inspected and simply falls through to the
     * vanilla bonemeal code path (verified against the Forge sources). The previous
     * {@code setResult(DENY)}-only implementation therefore blocked nothing - the action-bar
     * notification fired while the bone meal still worked and was consumed.
     */
    @SubscribeEvent
    public static void onBonemealUse(BonemealEvent event) {
        if (!ResearchLibServerConfig.enableActionLock()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (lockedAndNotified(player, BONEMEAL_USE)) {
            event.setCanceled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    /**
     * Resolves {@code player}'s scope (§6.5), asks {@link ActionLockSupport} whether {@code actionId}
     * is locked for it and, when it is, shows the §62 action-bar notice naming both the action and
     * the research node that would unlock it ({@link ActionLockSupport#lockedMessage}). The scope
     * key and overworld level are resolved once and shared between the two calls.
     *
     * <p>The pre-§91 portal lock deliberately did not go through here: {@code PortalSpawnEvent}
     * carries no player reference at all (see that method's Javadoc), so there is nobody to send
     * the message to - it cancels silently rather than broadcasting to everyone online, which would
     * spam players who had nothing to do with the portal.</p>
     */
    private static boolean lockedAndNotified(ServerPlayer player, ResourceLocation actionId) {
        ServerLevel overworld = player.getServer().overworld();
        // §81 (2026-10-31): Forge の FakePlayer も `instanceof ServerPlayer` を通る。
        //
        // Create の収穫機・Botania・各種自動化ブロックは FakePlayer 名義で行動するので、
        // per_player_scope=true や FTB Teams 環境ではそのフェイクプレイヤーのUUIDでスコープが
        // 解決され、「どのノードも解禁されていないスコープ」になって<b>永久にブロック</b>される。
        // プレイヤー不在のイベント(PortalSpawnEvent / FarmlandTrampleEvent の非プレイヤー経路)と
        // 同じ扱いにし、サーバー全体スコープで評価する。メッセージの宛先も存在しないので出さない。
        if (player instanceof FakePlayer) {
            // §99: a fake player is an unknown actor.
            return ActionLockSupport.isActionLocked(overworld, ResearchScopeResolver.get().scopeForUnknownActor().orElse(null), actionId);
        }
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        if (!ActionLockSupport.isActionLocked(overworld, scopeKey, actionId)) {
            return false;
        }
        player.displayClientMessage(ActionLockSupport.lockedMessage(overworld, scopeKey, actionId), true);
        return true;
    }

    private ActionLockEventHandler() {
    }
}
