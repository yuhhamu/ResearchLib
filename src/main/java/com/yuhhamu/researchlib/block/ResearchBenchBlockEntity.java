package com.yuhhamu.researchlib.block;

import com.mojang.datafixers.util.Either;
import com.yuhhamu.researchlib.core.data.ResearchBench;
import com.yuhhamu.researchlib.core.data.ResearchConversion;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.pack.PackItemHandler;
import com.yuhhamu.researchlib.core.pack.PackWear;
import com.yuhhamu.researchlib.core.progress.ResearchEtaTracker;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchWork;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The research bench block entity (design doc &sect;6.12, later extended with the "crank timing
 * challenge" QTE). Holds exactly one {@link ItemStackHandler} slot restricted to whichever single
 * item/tag the bench's {@code research_bench} -&gt; {@code research_conversion} chain accepts, plus
 * the placer's scope key (same pattern as {@link ResearchLabBlockEntity}).
 *
 * <p><b>Processing model (revised)</b>: while at least one player has this bench's GUI open
 * ({@link #viewers}, tracked by {@link ResearchBenchMenu} open/close), {@link #tickServer(ServerLevel)}
 * auto-advances the slot's current item exactly like {@link ResearchLabBlockEntity#serverTick} does
 * for the electric lab, using the accepted {@link ResearchConversion#processingTicks()} as one
 * cycle's length (accumulated in {@link #progressAccumulator}, a double so the QTE speed boost can
 * add fractional progress per tick). The old instant "one click = one item" {@code crank()} method
 * is gone: the crank button (via {@code CrankBenchPacket}) is now purely a QTE hit-timing input -
 * see {@link #attemptQteHit(ServerLevel, long)}.</p>
 *
 * <p><b>QTE ("timing challenge")</b>: every {@link #QTE_INTERVAL_TICKS} ticks of eligible auto-crank
 * time (GUI open + a valid item in the slot), {@link #startQte(ServerLevel)} opens a
 * {@link #QTE_DISPLAY_TICKS}-tick window with a randomly placed {@link #QTE_HIT_WINDOW_TICKS}-tick
 * hit zone inside it, recorded as absolute {@code gameTime} bounds so hit detection never depends on
 * wall-clock/network timing. Landing a crank click inside that hit zone sets
 * {@link #speedBoostActive} (1.5x auto-crank progress) until the *next* QTE window starts, at which
 * point it resets to {@code false} and must be earned again.</p>
 */
public class ResearchBenchBlockEntity extends BlockEntity implements MenuProvider {

    /** How often (in eligible ticks) a new QTE is announced: 160 ticks = 8 seconds. */
    private static final int QTE_INTERVAL_TICKS = 160;
    /**
     * 2026-09-11 (実機検証 FAIL「事前予告なしに出てくるため達成が困難」): the telegraph (lead-in) that
     * now precedes every scoreable window - 30 ticks = 1.5 seconds during which the client already
     * shows the bar, where the hit zone will be, and a countdown, but a click cannot score yet.
     * Before this the window simply appeared, giving the player no chance to get their cursor onto
     * the crank button in time.
     */
    private static final int QTE_LEAD_TICKS = 30;
    /** How long a QTE window stays on screen: 40 ticks = 2 seconds. */
    private static final int QTE_DISPLAY_TICKS = 40;
    /**
     * Width of the hit zone within a QTE window: 12 ticks = 0.6 seconds (was 8 before 2026-09-11 -
     * widened together with {@link #QTE_HIT_TOLERANCE_TICKS} after the 実機検証 FAIL
     * 「クランクでの加速が行えない」).
     */
    private static final int QTE_HIT_WINDOW_TICKS = 12;
    /**
     * 2026-09-11: extra slack, in ticks, granted on each side of the drawn hit zone. Absorbs the
     * sub-tick difference between what the client drew at the instant of the click and the integer
     * tick it reports, so a click that visually landed on the very edge of the green zone still
     * counts. Deliberately small - the zone the player aims at is still the one that is drawn.
     */
    private static final int QTE_HIT_TOLERANCE_TICKS = 2;
    /**
     * 2026-09-11: how far the client-reported click tick may differ from the server's own game time
     * before it is discarded as implausible (lag spike, or a forged packet) and the server's arrival
     * tick is used instead. 40 ticks = 2 seconds, i.e. a 2s round trip - anything beyond that is not
     * a connection the timing challenge can be played on anyway.
     */
    private static final int QTE_MAX_CLIENT_DRIFT_TICKS = 40;
    /** §81 [11]: minimum server ticks between two accepted crank clicks from one player. */
    private static final int QTE_MIN_CLICK_INTERVAL_TICKS = 2;
    /** Auto-crank progress multiplier while {@link #speedBoostActive} is true. */
    private static final double SPEED_BOOST_MULTIPLIER = 1.5;
    /** Sentinel "far in the past" gameTime so a freshly-loaded bench never reports an active QTE. */
    private static final long NO_QTE_SENTINEL = Long.MIN_VALUE / 2;

    private final ResourceLocation benchId;
    private UUID scopeKey;
    private final ItemStackHandler slot;
    private final LazyOptional<IItemHandler> slotCap;

    /** Players with this bench's {@link ResearchBenchMenu} currently open (server-side only). */
    private final Set<UUID> viewers = new HashSet<>();

    private double progressAccumulator = 0.0;
    /**
     * §84 (2026-12-03): §75's prepaid charge is gone here too. The bench wears the top pack in its
     * slot down tick by tick ({@link PackWear}) instead of taking a pack inside when a cycle starts,
     * so nothing is forfeit on a research switch and a partly-used pack can be taken out and used
     * elsewhere. This field only holds a pre-§84 save's prepaid pack until it is put back.
     */
    private ItemStack legacyChargeReturn = ItemStack.EMPTY;
    /** §84: wear of the pack in the slot, in permille - the GUI's cycle figure. */
    private int currentWearPermille = 0;
    /** The cycle length the bench is currently working at. */
    private long lastUnitWork = 0L;
    /** §43 (2026-08-19): the most recently computed {@code cycleTicks} target (science-cost or
     * legacy currency-cost, whichever {@link #tickServer} is currently using), mirrored to the
     * client via {@link #progressData} for {@code ResearchBenchScreen}'s cycle progress bar. Reset
     * to {@code 0} on every early-return path in {@link #tickServer} where no cycle is actively
     * progressing, so the GUI doesn't show a stale target. */
    private int lastCycleTicksTarget = 0;
    /** §53 (2026-09-08): the node id {@link #progressAccumulator} was last accumulated for - see
     * {@code ResearchLabBlockEntity#lastProcessedNodeId} for why switching nodes must discard it. */
    @Nullable
    private ResourceLocation lastProcessedNodeId = null;
    /** §71 (F-7): the research level {@link #progressAccumulator} was last accumulated for - see
     * {@code ResearchLabBlockEntity#lastProcessedLevel} for why a level change must discard it. */
    private int lastProcessedLevel = 0;
    /** §53 (2026-09-08, dedicated-server fix): client-side mirror of
     * {@code acceptedConversion().input()}, delivered through the menu open buffer. {@link
     * ResearchDataManager} is only populated server-side ({@code AddReloadListenerEvent}), so on a
     * dedicated server {@link #acceptedConversion()} returned {@code null} on the client and the
     * slot's {@code isItemValid} rejected everything - the player simply couldn't place a pack. */
    @Nullable
    private Either<ResourceLocation, TagKey<Item>> clientAcceptedInput = null;
    private int ticksUntilNextQte = QTE_INTERVAL_TICKS;
    private boolean speedBoostActive = false;
    /** Model animation (2026-09-10): set by {@link #tickServer} on every tick the cycle actually advanced;
     * consumed by {@link #updateActiveState} to drive the blockstate ACTIVE flag with a short hold time. */
    private boolean progressedThisTick = false;
    private int activeHoldTicks = 0;
    private static final int ACTIVE_HOLD_TICKS = 10;
    /** Client-side mirror of {@link #speedBoostActive}, synced through the block update tag so the
     * renderer can speed the writing animation up while the QTE bonus is active. */
    private boolean clientSpeedBoost = false;
    private long qteStartGameTime = NO_QTE_SENTINEL;
    private long qteHitStartGameTime = NO_QTE_SENTINEL;
    private long qteHitEndGameTime = NO_QTE_SENTINEL;
    /** §81 [11]: the {@link #qteStartGameTime} of the window that has already been scored, so one
     * window can grant the boost at most once. */
    private long qteScoredWindowStart = NO_QTE_SENTINEL;
    /** §81 [11]: per-player server tick of the last accepted crank click (rate limit). Server-side
     * only and pruned against {@link #viewers}, so it never outlives the GUI being open. */
    private final Map<UUID, Long> lastCrankTick = new HashMap<>();

    public ResearchBenchBlockEntity(BlockPos pos, BlockState state, ResourceLocation benchId) {
        super(ModBlockEntities.RESEARCH_BENCH.get(), pos, state);
        this.benchId = benchId;
        this.slot = new PackItemHandler(1) { // §84: wear-aware merge/split
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return acceptsItem(stack);
            }
        };
        this.slotCap = LazyOptional.of(() -> slot);
    }

    @Nullable
    private ResearchBench benchData() {
        return ResearchDataManager.benches().get(benchId);
    }

    /** The single {@link ResearchConversion} this bench accepts (&sect;6.12's "one science pack only" restriction), if loaded. */
    @Nullable
    public ResearchConversion acceptedConversion() {
        ResearchBench bench = benchData();
        return bench == null ? null : ResearchDataManager.conversions().get(bench.acceptedConversion());
    }

    private static boolean matchesConversion(ItemStack stack, ResearchConversion conversion) {
        return conversion.matches(stack); // §53: single shared definition, see ResearchConversion#matches
    }

    /** §53: side-aware accepted-item test - the server consults the loaded {@code
     * research_conversion}, the client the matcher it received in the menu open buffer. */
    private boolean acceptsItem(ItemStack stack) {
        if (level != null && level.isClientSide) {
            return clientAcceptedInput != null && ResearchConversion.matches(clientAcceptedInput, stack);
        }
        ResearchConversion conversion = acceptedConversion();
        return conversion != null && conversion.matches(stack);
    }

    /** §53: writes this bench's accepted-item matcher into the menu open buffer (server-side, from
     * {@code ResearchBenchBlock#use}). */
    public void writeClientAcceptedInput(FriendlyByteBuf buf) {
        ResearchConversion conversion = acceptedConversion();
        buf.writeBoolean(conversion != null);
        if (conversion != null) {
            ResearchConversion.writeInput(buf, conversion.input());
        }
    }

    /** §53: applies what {@link #writeClientAcceptedInput} wrote (client-side only). */
    public void applyClientAcceptedInput(@Nullable Either<ResourceLocation, TagKey<Item>> input) {
        if (level != null && !level.isClientSide) {
            return; // server-side data is authoritative
        }
        this.clientAcceptedInput = input;
    }

    public void setScopeKey(UUID scopeKey) {
        this.scopeKey = scopeKey;
        setChanged();
    }

    public ItemStackHandler slot() {
        return slot;
    }

    /** §43 (2026-08-19): client sync for {@code ResearchBenchScreen}'s cycle progress bar - same
     * {@code ContainerData} pattern as {@code ResearchLabBlockEntity#energyData}. Index 0 mirrors
     * {@link #progressAccumulator} (rounded to the nearest tick), index 1 mirrors
     * {@link #lastCycleTicksTarget}. */
    private final ContainerData progressData = new ContainerData() {
        @Override
        public int get(int index) {
            // §75: index 0 now carries THIS bench's own cycle progress in permille (the prepaid work
            // it has spent), since the science path no longer uses progressAccumulator at all.
            // §81 [12] (2026-10-31): index 1 is a TICK COUNT and reaches
            // ResearchLevels.MAX_SCALED_TICKS (72,000), while ContainerData travels as a short -
            // anything from 32768 up arrived mangled. It is split into two 15-bit halves (index 2
            // carries the high one) and recombined in lastCycleTicksTarget().
            return switch (index) {
                case 0 -> cyclePermilleServer();
                case 1 -> low15(lastCycleTicksTarget);
                default -> high15(lastCycleTicksTarget);
            };
        }
        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> clientCyclePermille = value;
                case 1 -> clientCycleTicksLow = value;
                default -> clientCycleTicksHigh = value;
            }
        }
        @Override
        public int getCount() {
            return 3;
        }
    };

    // §81 [12]: client-side halves of lastCycleTicksTarget, kept apart from the server-side field so
    // a half-applied sync can never be read back as an authoritative server value.
    private int clientCycleTicksLow = 0;
    private int clientCycleTicksHigh = 0;

    /** §81 [12]: largest value the two-short split can carry (both halves stay a positive short). */
    private static final int MAX_SPLIT_VALUE = (1 << 30) - 1;

    private static int low15(int value) {
        return Math.max(0, Math.min(MAX_SPLIT_VALUE, value)) & 0x7FFF;
    }

    private static int high15(int value) {
        return (Math.max(0, Math.min(MAX_SPLIT_VALUE, value)) >>> 15) & 0x7FFF;
    }

    private static int join15(int low, int high) {
        return (Math.max(0, high) << 15) | (Math.max(0, low) & 0x7FFF);
    }

    public ContainerData progressData() {
        return progressData;
    }

    /** §75: this bench's own cycle progress in permille, computed server-side from the prepaid work. */
    private int cyclePermilleServer() {
        return currentWearPermille; // §84: wear of the pack being used
    }

    private int clientCyclePermille = 0;

    /** §75: client-side mirror of {@link #cyclePermilleServer}, filled by {@link #progressData}. */
    public int cyclePermille() {
        return clientCyclePermille;
    }

    /** §43: server-authoritative accessor mirroring {@link #lastCycleTicksTarget} - client-side,
     * the same field is populated via {@link #progressData}'s set(). */
    public int lastCycleTicksTarget() {
        // §81 [12]: client-side the value arrives as two 15-bit halves - see progressData.
        return level != null && level.isClientSide
                ? join15(clientCycleTicksLow, clientCycleTicksHigh)
                : lastCycleTicksTarget;
    }

    /** Called by {@link ResearchBenchMenu} whenever a player opens this bench's GUI. */
    public void addViewer(UUID playerId) {
        viewers.add(playerId);
    }

    /** Called by {@link ResearchBenchMenu#removed(Player)} whenever a viewer closes this bench's GUI. */
    public void removeViewer(UUID playerId) {
        viewers.remove(playerId);
    }

    public int viewerCount() {
        return viewers.size();
    }

    public boolean speedBoostActive() {
        return speedBoostActive;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ResearchBenchBlockEntity be) {
        if (!level.isClientSide) {
            be.progressedThisTick = false;
            be.tickServer((ServerLevel) level);
            be.updateActiveState(level, pos);
        }
    }

    /** Flips the blockstate ACTIVE flag to match whether the cycle advanced recently (2026-09-10 model animation). */
    private void updateActiveState(Level level, BlockPos pos) {
        if (progressedThisTick) {
            activeHoldTicks = ACTIVE_HOLD_TICKS;
        } else if (activeHoldTicks > 0) {
            activeHoldTicks--;
        }
        boolean desired = activeHoldTicks > 0;
        BlockState current = level.getBlockState(pos);
        if (current.getBlock() instanceof ResearchBenchBlock && current.getValue(ResearchBenchBlock.ACTIVE) != desired) {
            level.setBlock(pos, current.setValue(ResearchBenchBlock.ACTIVE, desired), Block.UPDATE_CLIENTS);
        }
    }

    public boolean clientSpeedBoost() {
        return clientSpeedBoost;
    }

    private void setSpeedBoostActive(boolean active) {
        if (speedBoostActive == active) {
            return;
        }
        speedBoostActive = active;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = level.getBlockState(worldPosition);
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    // --- client sync of the renderer-facing state (speed boost only; ACTIVE travels in the blockstate) ---

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("speed_boost_active", speedBoostActive);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        // deliberately NOT load(tag): the update tag is a renderer-only subset and must not reset
        // the client's copy of the slot/QTE fields that the open menu is looking at
        clientSpeedBoost = tag.getBoolean("speed_boost_active");
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        if (tag != null) {
            handleUpdateTag(tag);
        }
    }

    /**
     * The "auto-crank": while at least one player has the GUI open and the slot holds a valid
     * item, accumulates {@link #progressAccumulator} by 1.0 per tick (1.5 while
     * {@link #speedBoostActive}); once a full {@link ResearchConversion#processingTicks()} cycle has
     * accumulated, consumes one item and credits the conversion's currency exactly like the old
     * {@code crank()} did. Also drives the QTE timer ({@link #QTE_INTERVAL_TICKS}).
     */
    private void tickServer(ServerLevel level) {
        returnLegacyCharge(); // §84: once, for a save written before §84
        if (viewers.isEmpty()) {
            return;
        }
        if (scopeKey == null) {
            return;
        }
        ResearchConversion conversion = acceptedConversion();
        if (conversion == null) {
            lastCycleTicksTarget = 0; // §43: no accepted conversion, nothing for the progress bar to show
            return;
        }
     ItemStack stack = slot.getStackInSlot(0);
        boolean validItem = matchesConversion(stack, conversion);

        if (!validItem) {
            lastCycleTicksTarget = 0; // §43: nothing in the slot, no cycle actively progressing
            return;
        }

        ServerLevel overworld = level.getServer().overworld();
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> selectedOpt = progress.activeNode(); // §60: queue head = 研究中のノード
        // §53: a node switch (or /research grant clearing the selection) must discard the partially
        // accumulated cycle instead of carrying it into the next node's very first tick.
        ResourceLocation currentNodeId = selectedOpt.orElse(null);
        int currentLevel = currentNodeId == null ? 0 : ResearchProgressStore.activeLevel(overworld, scopeKey, currentNodeId);
        if (!Objects.equals(currentNodeId, lastProcessedNodeId) || currentLevel != lastProcessedLevel) {
            lastProcessedNodeId = currentNodeId;
            lastProcessedLevel = currentLevel; // §71
            progressAccumulator = 0.0;
            setChanged();
        }
        if (selectedOpt.isEmpty()) {
            lastCycleTicksTarget = 0;
            // §81 [2]/[3]: the research finished (or was dequeued) while this bench held a prepaid
            // cycle. §75 left it in the machine for ever; retire it instead - an untouched pack comes
            // back to the slot, a partly-spent one is forfeit (its work is already banked).
            clearScienceCharge();
            return; // §6.3/§6.12: idle without a selected node, same as the electric lab
        }
        ResearchNode node = ResearchDataManager.nodes().get(selectedOpt.get());
        if (node == null) {
            lastCycleTicksTarget = 0;
            clearScienceCharge(); // §81 [2]
            return;
        }
        // §60: same "head with unmet prerequisites does not progress" gate the electric lab applies -
        // the item in the slot must not be consumed for a node that cannot legally advance.
        if (!ResearchProgressStore.prerequisitesMet(overworld, scopeKey, selectedOpt.get())) {
            lastCycleTicksTarget = 0;
            clearScienceCharge(); // §81 [3]: a /research revoke mid-cycle no longer eats the prepayment
            return;
        }

        // §42 (2026-08-19, design correction of §41): a node's processing time/cycle count now
        // live on the node itself (ResearchNode.ScienceProcessing), shared by every required pack,
        // rather than being read off the individual research_conversion. The bench structurally
        // supports only single-pack science-pack-cost nodes (§6.12's "one science pack only"
        // restriction) - a multi-pack node, or one whose single required pack isn't this bench's
        // own accepted conversion, simply cannot be processed here and the bench idles.
        boolean scienceMode = node.scienceCost().isPresent();
        int cycleTicks;
        if (scienceMode) {
            ResearchNode.ScienceProcessing sp = node.scienceCost().get();
            ResearchBench bench = benchData();
            if (sp.packs().size() != 1 || bench == null || !sp.packs().get(0).equals(bench.acceptedConversion())) {
                lastCycleTicksTarget = 0;
                clearScienceCharge(); // §81 [2]: this bench cannot work on the new head at all
                return; // structurally unsupported at the bench (§6.12/§42) - stays idle
            }
            // §71 (F-7): the current level's cycle length - identical to sp.processingTicks() for a
            // node without `levels`, so the bench is unchanged for every pre-§71 node.
            cycleTicks = Math.max(1, node.effectiveProcessingTicks(currentLevel));
        } else {
            Set<ResourceLocation> neededCurrencies = node.cost().stream()
                    .map(ResearchNode.CostEntry::currency)
                    .collect(java.util.stream.Collectors.toSet());
            if (!neededCurrencies.contains(conversion.currency())) {
                lastCycleTicksTarget = 0;
                return; // §6.3: the selected node has no use for this currency right now
            }
            cycleTicks = Math.max(1, conversion.processingTicks());
        }
        lastCycleTicksTarget = cycleTicks; // §43: mirrored to the client for the progress bar denominator

        // §93 (2026-12-03, 実機: 研究が完了して「研究が選択されていません」の研究台でも QTE が出続けた):
        // the QTE timer used to run whenever a valid pack sat in the slot, before any of the
        // "can this bench actually advance the head?" checks above. A boost that cannot speed
        // anything up is a prompt with no effect, so the timer now only runs past those checks.
        ticksUntilNextQte--;
        if (ticksUntilNextQte <= 0) {
            startQte(level);
            ticksUntilNextQte = QTE_INTERVAL_TICKS;
        }

        // §69 (F-4): a hand-cranked bench counts toward the completion estimate exactly like a lab
        // does, but only in §42 cycle mode (the legacy currency path has no cycle count to estimate
        // against). Reported at the base 1 tick/tick rate: the QTE speed boost (§6.12, 1.5x) depends
        // on a player continuing to hit the timing window, so folding it in would promise a finish
        // time that only holds while somebody keeps playing the minigame. Reaching this line already
        // means viewers != empty and a valid item is in the slot, i.e. genuinely supplied.
        if (scienceMode) {
            ResearchEtaTracker.report(scopeKey, level, worldPosition, selectedOpt.get(), cycleTicks, true);
            // §81 [4]: publish this bench's prepaid work - see ResearchEtaTracker#inFlightWorkFor.
            ResearchEtaTracker.updateInFlight(scopeKey, level, worldPosition, 0L); // §84: nothing held in flight
        }

        double increment = speedBoostActive ? SPEED_BOOST_MULTIPLIER : 1.0;
        progressedThisTick = true; // 2026-09-10: drives the blockstate ACTIVE flag / writing animation

        if (scienceMode) {
            // §74: the bench contributes to the scope's SHARED work pool exactly like a research lab
            // does, which is what lets a bench and a lab work on one research together.
            // §75: and it prepays, exactly like the lab - the pack leaves the slot when the cycle
            // starts, not when it ends.
            ResourceLocation activeId = selectedOpt.get();
            long unit = ResearchWork.unitWork(cycleTicks);
            this.lastUnitWork = unit;
            // §84: the pack in the slot is worn down directly - see PackWear. The contribution is
            // capped by what the stack can still pay for, and only what the shared pool actually
            // absorbed is billed (rounded up), so a clamped or rejected contribution costs nothing.
            long contribution = Math.max(1L, Math.round(increment * ResearchWork.SCALE));
            contribution = Math.min(contribution, PackWear.availableWork(slot.getStackInSlot(0), unit));
            if (contribution <= 0) {
                return;
            }
            // The bench has no module slots at all (§6.12), so it never earns free productivity work.
            ResearchProgressStore.WorkResult result = ResearchProgressStore.contributeScienceWork(
                    overworld, scopeKey, activeId, currentLevel, contribution, 0L);
            long wear = PackWear.wearFor(result.absorbedWork(), unit);
            if (wear > 0) {
                slot.setStackInSlot(0, PackWear.consume(slot.getStackInSlot(0), wear));
            }
            currentWearPermille = (int) (PackWear.get(slot.getStackInSlot(0)) * 1000L / PackWear.SCALE);
            // §81 [1]: completion / level-up / queue changes are broadcast by ResearchProgressStore
            // itself; this only covers the mid-research cycle notches, which change no queue.
            if (result.boundariesCrossed() > 0) {
                NetworkHandler.syncToScope(overworld, scopeKey);
            }
            setChanged();
            return;
        }
        clearScienceCharge(); // §81 [2]: a legacy currency node cannot spend a §75 science charge

        // Legacy per-currency cost path (§6.3), unchanged: it still owns progressAccumulator, and
        // with it the §53/§71 "discard the in-flight cycle when the node or level changed" guard
        // above - that guard is meaningless for the shared-pool path and applies only here now.
        progressAccumulator += increment;
        if (progressAccumulator >= cycleTicks) {
            progressAccumulator -= cycleTicks;
            // §86: one pack's worth from the top - with "take the worn one first" a plain extract
            // would eat the partly-used pack whole and lose what was left of it.
            slot.setStackInSlot(0, PackWear.consume(slot.getStackInSlot(0), PackWear.SCALE));
            ResearchProgressStore.addCurrencyAndCheckUnlock(overworld, scopeKey, conversion.currency(), conversion.amount());
            NetworkHandler.syncToScope(overworld, scopeKey);
            setChanged();
        }
    }

    /** §84: resets the GUI's cycle figure when the bench has no §42 science target. (Before §84 this
     * also retired the prepaid charge; partly-used packs now simply stay worn in the slot.) */
    private void clearScienceCharge() {
        currentWearPermille = PackWear.get(slot.getStackInSlot(0)) * 1000 / PackWear.SCALE;
        lastUnitWork = 0L;
    }

    /** §84: puts a pre-§84 save's prepaid pack back into the slot (worn), or drops it if it no longer fits. */
    private void returnLegacyCharge() {
        if (legacyChargeReturn.isEmpty() || level == null || level.isClientSide) {
            return;
        }
        ItemStack remainder = slot.insertItem(0, legacyChargeReturn.copy(), false);
        legacyChargeReturn = ItemStack.EMPTY;
        if (!remainder.isEmpty()) {
            SimpleContainer bag = new SimpleContainer(1);
            bag.setItem(0, remainder);
            Containers.dropContents(level, worldPosition, bag);
        }
        setChanged();
    }

    /**
     * §81 [5] (2026-10-31): everything a broken bench should give back - the science pack in its
     * slot and an untouched prepaid one. Neither {@code onRemove} nor {@code getDrops} was overridden
     * anywhere in the mod and the loot table lists only the block item, so moving a bench destroyed
     * its contents silently.
     */
    public List<ItemStack> contentsForDrop() {
        List<ItemStack> drops = new ArrayList<>();
        ItemStack stack = slot.getStackInSlot(0);
        if (!stack.isEmpty()) {
            drops.add(stack.copy());
        }
        if (!legacyChargeReturn.isEmpty()) { // §84: a pre-§84 prepaid pack not yet put back
            drops.add(legacyChargeReturn.copy());
        }
        return drops;
    }

    /**
     * §81 [17]: adopts {@code candidate} as this bench's research scope if it has none yet - see
     * {@code ResearchLabBlockEntity#adoptScopeKeyIfUnset}. A bench placed by {@code /setblock} or a
     * fake player was otherwise permanently inert with no explanation.
     *
     * @return {@code true} if this call set the scope
     */
    public boolean adoptScopeKeyIfUnset(UUID candidate) {
        if (scopeKey != null || candidate == null) {
            return false;
        }
        setScopeKey(candidate);
        return true;
    }

    /** §81 [17]: the research scope this bench contributes to, or {@code null} if it has none. */
    @Nullable
    public UUID scopeKey() {
        return scopeKey;
    }

    /**
     * Announces a new QTE: resets {@link #speedBoostActive}, picks a random hit zone, and tells the
     * viewers about it {@link #QTE_LEAD_TICKS} ticks <b>before</b> the scoreable window opens.
     *
     * <p>2026-09-11: the window itself now starts at {@code gameTime + QTE_LEAD_TICKS}; the hit-zone
     * offsets sent to the client stay relative to that window start, so the client's bar maths is
     * unchanged - it simply spends the lead-in drawing the same bar greyed out with a countdown.</p>
     */
    private void startQte(ServerLevel level) {
        setSpeedBoostActive(false);
        long gameTime = level.getGameTime();
        long windowStart = gameTime + QTE_LEAD_TICKS;
        this.qteStartGameTime = windowStart;
        int maxHitStartOffset = QTE_DISPLAY_TICKS - QTE_HIT_WINDOW_TICKS;
        int hitStartOffset = level.getRandom().nextInt(maxHitStartOffset + 1);
        this.qteHitStartGameTime = windowStart + hitStartOffset;
        this.qteHitEndGameTime = qteHitStartGameTime + QTE_HIT_WINDOW_TICKS;
        setChanged();
        notifyViewersQteStart(level, gameTime, hitStartOffset, hitStartOffset + QTE_HIT_WINDOW_TICKS);
    }

    private void notifyViewersQteStart(ServerLevel level, long telegraphGameTime, int hitStartTick, int hitEndTick) {
        if (viewers.isEmpty()) {
            return;
        }
        PlayerList playerList = level.getServer().getPlayerList();
        for (UUID id : viewers) {
            ServerPlayer player = playerList.getPlayer(id);
            if (player != null) {
                NetworkHandler.sendStartBenchQte(player, telegraphGameTime, QTE_LEAD_TICKS, QTE_DISPLAY_TICKS,
                        hitStartTick, hitEndTick);
            }
        }
    }

    private boolean isQteActive(long gameTime) {
        return gameTime >= qteStartGameTime && gameTime < qteStartGameTime + QTE_DISPLAY_TICKS;
    }

    /** §93: the lead-in before the window opens - the QTE is on screen but cannot be hit yet. */
    private boolean isQteTelegraph(long gameTime) {
        return gameTime >= qteStartGameTime - QTE_LEAD_TICKS && gameTime < qteStartGameTime;
    }

    /** The drawn hit zone widened by {@link #QTE_HIT_TOLERANCE_TICKS} on each side (2026-09-11). */
    private boolean isInHitWindow(long gameTime) {
        return gameTime >= qteHitStartGameTime - QTE_HIT_TOLERANCE_TICKS
                && gameTime < qteHitEndGameTime + QTE_HIT_TOLERANCE_TICKS;
    }

    /**
     * Handles one crank-button click as a QTE hit attempt ({@code CrankBenchPacket}'s server
     * handler). Does nothing if no QTE window is active; if one is active and the click falls inside
     * its hit zone, sets {@link #speedBoostActive} (success) - any other click inside an
     * active-but-missed window, or after the window has closed, is a no-op (failure, no penalty).
     * Returns whether the click actually scored a hit.
     *
     * <p><b>2026-09-11 (実機検証 FAIL「クランクでの加速が行えない」)</b>: judged against the tick the
     * CLIENT reports having clicked on, not the tick the packet happened to arrive on. A round trip
     * of even a few ticks pushed every click past a hit zone barely half a second wide, so the boost
     * was in practice unreachable off a LAN. The reported tick is only trusted while it is within
     * {@link #QTE_MAX_CLIENT_DRIFT_TICKS} of the server's own game time, and it is still checked
     * against the server-side window bounds - so it can shift the judgement by at most the latency
     * it is there to compensate for, never conjure a hit outside the window. The server's own
     * arrival tick is accepted as an alternative, so a click that was already inside the zone on
     * arrival still counts even if the reported tick is rejected.</p>
     */
    public boolean attemptQteHit(ServerLevel level, @Nullable ServerPlayer player, long clientGameTime) {
        return attemptQte(level, player, clientGameTime) == QteAttempt.HIT;
    }

    /**
     * §93 (2026-12-03): the verdict of one QTE input. {@link #IGNORED} is a press that was not
     * judged at all - rate-limited, or made after this window already scored - and must not flash
     * 「ミス」 over the 「成功!」 the player just earned (seen in 実機: holding/mashing Space after a hit).
     */
    public enum QteAttempt { HIT, MISS, IGNORED }

    public QteAttempt attemptQte(ServerLevel level, @Nullable ServerPlayer player, long clientGameTime) {
        long serverTime = level.getGameTime();
        // §81 [11] (2026-10-31): rate limit. There was none at all, so a modified client could send
        // CrankBenchPacket every tick; each one did a window test and a BenchQteResultPacket went
        // back. One click per QTE_MIN_CLICK_INTERVAL_TICKS per player is far more than the minigame
        // needs (the hit zone is 12 ticks wide).
        UUID clickerId = player == null ? null : player.getUUID();
        if (clickerId != null) {
            Long last = lastCrankTick.get(clickerId);
            if (last != null && serverTime - last < QTE_MIN_CLICK_INTERVAL_TICKS && serverTime >= last) {
                return QteAttempt.IGNORED;
            }
            lastCrankTick.put(clickerId, serverTime);
            lastCrankTick.keySet().retainAll(viewers); // only viewers can crank; keeps the map bounded
        }
        // §81 [11]: the client-reported tick is trusted only up to the round trip it is there to
        // compensate for. A flat ±40 ticks let a LAN client claim a two-second-old tick, i.e. hand
        // it any value inside the window it was told about by StartBenchQtePacket.
        int allowedDrift = Math.min(QTE_MAX_CLIENT_DRIFT_TICKS, latencyDriftTicks(player));
        boolean plausible = Math.abs(serverTime - clientGameTime) <= allowedDrift;
        long judged = plausible ? clientGameTime : serverTime;
        // §93: a press during the lead-in (telegraph) is an early press - a miss - just like one
        // inside the window but outside the zone. A press with no QTE on screen at all is ignored.
        boolean onScreen = isQteActive(judged) || isQteActive(serverTime)
                || isQteTelegraph(judged) || isQteTelegraph(serverTime);
        if (!onScreen) {
            return QteAttempt.IGNORED;
        }
        // §81 [11]: at most ONE success per window. Without this a client that spams the crank
        // through a window - or simply clicks twice - could re-arm the 1.5x boost repeatedly, and a
        // forged packet only had to land once anywhere in the 40-tick display to score.
        if (qteScoredWindowStart == qteStartGameTime) {
            return QteAttempt.IGNORED;
        }
        if ((isQteActive(judged) && isInHitWindow(judged)) || (isQteActive(serverTime) && isInHitWindow(serverTime))) {
            qteScoredWindowStart = qteStartGameTime;
            setChanged();
            setSpeedBoostActive(true);
            return QteAttempt.HIT;
        }
        // §93 (ユーザー指示「ミスしたら終了させてください」): a miss ends this QTE. Before, misses cost
        // nothing, so mashing Space through the window always scored. The window is marked as
        // resolved exactly like a hit, so every later press in it is IGNORED.
        qteScoredWindowStart = qteStartGameTime;
        setChanged();
        return QteAttempt.MISS;
    }

    /**
     * §81 [11]: how many ticks of client-reported clock drift this player's connection can justify -
     * their ping, in ticks, plus one tick of slack for the sub-tick offset between the frame they
     * clicked on and the tick they report. {@code 0} latency (singleplayer / an unknown player) still
     * allows that one tick.
     */
    private static int latencyDriftTicks(@Nullable ServerPlayer player) {
        int latencyMs = player == null ? 0 : Math.max(0, player.latency);
        return 1 + (int) Math.min(QTE_MAX_CLIENT_DRIFT_TICKS, Math.ceil(latencyMs / 50.0));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.research_lib.research_bench");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ResearchBenchMenu(containerId, inventory, this);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return slotCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        slotCap.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("slot", slot.serializeNBT());
        if (scopeKey != null) {
            tag.putUUID("scope_key", scopeKey);
        }
        tag.putDouble("progress_accumulator", progressAccumulator);
        if (!legacyChargeReturn.isEmpty()) {
            tag.put("legacy_charge_return", legacyChargeReturn.save(new CompoundTag())); // §84
        }
        tag.putLong("qte_scored_window", qteScoredWindowStart); // §81 [11]
        if (lastProcessedNodeId != null) {
            tag.putString("last_processed_node", lastProcessedNodeId.toString()); // §53
        }
        tag.putInt("last_processed_level", lastProcessedLevel); // §71
        tag.putInt("ticks_until_next_qte", ticksUntilNextQte);
        tag.putBoolean("speed_boost_active", speedBoostActive);
        tag.putLong("qte_start_game_time", qteStartGameTime);
        tag.putLong("qte_hit_start_game_time", qteHitStartGameTime);
        tag.putLong("qte_hit_end_game_time", qteHitEndGameTime);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("slot")) {
            slot.deserializeNBT(tag.getCompound("slot"));
        }
        if (tag.contains("scope_key")) {
            this.scopeKey = tag.getUUID("scope_key");
        }
        progressAccumulator = tag.contains("progress_accumulator") ? tag.getDouble("progress_accumulator") : 0.0;
        // §84: migration - a pre-§84 save's prepaid pack goes back into the slot, worn by the share
        // of the cycle that had already been spent.
        legacyChargeReturn = tag.contains("legacy_charge_return")
                ? ItemStack.of(tag.getCompound("legacy_charge_return"))
                : ItemStack.EMPTY;
        long oldWork = tag.getLong("charged_work");
        long oldUnit = tag.getLong("charged_unit_work");
        if (legacyChargeReturn.isEmpty() && oldWork > 0 && oldUnit > 0 && tag.contains("charged_item")) {
            ItemStack old = ItemStack.of(tag.getCompound("charged_item"));
            if (!old.isEmpty()) {
                PackWear.set(old, (int) Math.max(0L, Math.min(PackWear.SCALE - 1L,
                        (oldUnit - Math.min(oldWork, oldUnit)) * PackWear.SCALE / oldUnit)));
                legacyChargeReturn = old;
            }
        }
        qteScoredWindowStart = tag.contains("qte_scored_window") // §81 [11]
                ? tag.getLong("qte_scored_window")
                : NO_QTE_SENTINEL;
        lastProcessedLevel = tag.getInt("last_processed_level"); // §71
        lastProcessedNodeId = tag.contains("last_processed_node")
                ? ResourceLocation.tryParse(tag.getString("last_processed_node"))
                : null; // §53
        ticksUntilNextQte = tag.contains("ticks_until_next_qte") ? tag.getInt("ticks_until_next_qte") : QTE_INTERVAL_TICKS;
        speedBoostActive = tag.getBoolean("speed_boost_active");
        qteStartGameTime = tag.contains("qte_start_game_time") ? tag.getLong("qte_start_game_time") : NO_QTE_SENTINEL;
        qteHitStartGameTime = tag.contains("qte_hit_start_game_time") ? tag.getLong("qte_hit_start_game_time") : NO_QTE_SENTINEL;
        qteHitEndGameTime = tag.contains("qte_hit_end_game_time") ? tag.getLong("qte_hit_end_game_time") : NO_QTE_SENTINEL;
    }
}
