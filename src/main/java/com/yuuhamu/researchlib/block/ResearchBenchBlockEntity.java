package com.yuuhamu.researchlib.block;

import com.yuuhamu.researchlib.core.data.ResearchBench;
import com.yuuhamu.researchlib.core.data.ResearchConversion;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import com.yuuhamu.researchlib.network.NetworkHandler;
import com.yuuhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.HashSet;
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
 * see {@link #attemptQteHit(ServerLevel)}.</p>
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

    /** How often (in eligible ticks) a new QTE window opens: 160 ticks = 8 seconds. */
    private static final int QTE_INTERVAL_TICKS = 160;
    /** How long a QTE window stays on screen: 40 ticks = 2 seconds. */
    private static final int QTE_DISPLAY_TICKS = 40;
    /** Width of the hit zone within a QTE window: 8 ticks = 0.4 seconds. */
    private static final int QTE_HIT_WINDOW_TICKS = 8;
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
    private int ticksUntilNextQte = QTE_INTERVAL_TICKS;
    private boolean speedBoostActive = false;
    private long qteStartGameTime = NO_QTE_SENTINEL;
    private long qteHitStartGameTime = NO_QTE_SENTINEL;
    private long qteHitEndGameTime = NO_QTE_SENTINEL;

    public ResearchBenchBlockEntity(BlockPos pos, BlockState state, ResourceLocation benchId) {
        super(ModBlockEntities.RESEARCH_BENCH.get(), pos, state);
        this.benchId = benchId;
        this.slot = new ItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                ResearchConversion conversion = acceptedConversion();
                return conversion != null && matchesConversion(stack, conversion);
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
        if (stack.isEmpty()) {
            return false;
        }
        return conversion.input().map(
                id -> id.equals(ForgeRegistries.ITEMS.getKey(stack.getItem())),
                tag -> stack.is(tag)
        );
    }

    public void setScopeKey(UUID scopeKey) {
        this.scopeKey = scopeKey;
        setChanged();
    }

    public ItemStackHandler slot() {
        return slot;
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
            be.tickServer((ServerLevel) level);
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
        if (viewers.isEmpty()) {
            return;
        }
        if (scopeKey == null) {
            return;
        }
        ResearchConversion conversion = acceptedConversion();
        if (conversion == null) {
            return;
        }
     ItemStack stack = slot.getStackInSlot(0);
        boolean validItem = matchesConversion(stack, conversion);

        if (validItem) {
            ticksUntilNextQte--;
            if (ticksUntilNextQte <= 0) {
                startQte(level);
                ticksUntilNextQte = QTE_INTERVAL_TICKS;
            }
        }

        if (!validItem) {
            return; // nothing to process this tick, but the QTE timer above still ran
        }

        ServerLevel overworld = level.getServer().overworld();
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> selectedOpt = progress.selectedNode();
        if (selectedOpt.isEmpty()) {
            return; // §6.3/§6.12: idle without a selected node, same as the electric lab
        }
        ResearchNode node = ResearchDataManager.nodes().get(selectedOpt.get());
        if (node == null) {
            return;
        }
        Set<ResourceLocation> neededCurrencies = node.cost().stream()
                .map(ResearchNode.CostEntry::currency)
                .collect(java.util.stream.Collectors.toSet());
        if (!neededCurrencies.contains(conversion.currency())) {
            return; // §6.3: the selected node has no use for this currency right now
        }

        double increment = speedBoostActive ? SPEED_BOOST_MULTIPLIER : 1.0;
        progressAccumulator += increment;
        int cycleTicks = Math.max(1, conversion.processingTicks());
        if (progressAccumulator >= cycleTicks) {
            progressAccumulator -= cycleTicks;
            slot.extractItem(0, 1, false);
            ResearchProgressStore.addCurrencyAndCheckUnlock(overworld, scopeKey, conversion.currency(), conversion.amount());
            NetworkHandler.syncToScope(overworld, scopeKey);
            setChanged();
        }
    }

    /** Opens a new QTE window: resets {@link #speedBoostActive} and picks a random hit zone inside it. */
    private void startQte(ServerLevel level) {
        speedBoostActive = false;
        long gameTime = level.getGameTime();
        this.qteStartGameTime = gameTime;
        int maxHitStartOffset = QTE_DISPLAY_TICKS - QTE_HIT_WINDOW_TICKS;
        int hitStartOffset = level.getRandom().nextInt(maxHitStartOffset + 1);
        this.qteHitStartGameTime = gameTime + hitStartOffset;
        this.qteHitEndGameTime = qteHitStartGameTime + QTE_HIT_WINDOW_TICKS;
        setChanged();
        notifyViewersQteStart(level, gameTime, hitStartOffset, hitStartOffset + QTE_HIT_WINDOW_TICKS);
    }

    private void notifyViewersQteStart(ServerLevel level, long startGameTime, int hitStartTick, int hitEndTick) {
        if (viewers.isEmpty()) {
            return;
        }
        PlayerList playerList = level.getServer().getPlayerList();
        for (UUID id : viewers) {
            ServerPlayer player = playerList.getPlayer(id);
            if (player != null) {
                NetworkHandler.sendStartBenchQte(player, startGameTime, QTE_DISPLAY_TICKS, hitStartTick, hitEndTick);
            }
        }
    }

    private boolean isQteActive(long gameTime) {
        return gameTime >= qteStartGameTime && gameTime < qteStartGameTime + QTE_DISPLAY_TICKS;
    }

    private boolean isInHitWindow(long gameTime) {
        return gameTime >= qteHitStartGameTime && gameTime < qteHitEndGameTime;
    }

    /**
     * Handles one crank-button click as a QTE hit attempt ({@code CrankBenchPacket}'s server
     * handler). Does nothing if no QTE window is currently active; if one is active and
     * {@code gameTime} falls inside its hit zone, sets {@link #speedBoostActive} (success) - any
     * other click inside an active-but-missed window, or after the window has already closed, is a
     * no-op (failure, no penalty). Returns whether the click actually scored a hit.
     */
    public boolean attemptQteHit(ServerLevel level) {
        long gameTime = level.getGameTime();
        if (!isQteActive(gameTime)) {
            return false;
        }
        if (isInHitWindow(gameTime)) {
            speedBoostActive = true;
            setChanged();
            return true;
        }
        return false;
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
        ticksUntilNextQte = tag.contains("ticks_until_next_qte") ? tag.getInt("ticks_until_next_qte") : QTE_INTERVAL_TICKS;
        speedBoostActive = tag.getBoolean("speed_boost_active");
        qteStartGameTime = tag.contains("qte_start_game_time") ? tag.getLong("qte_start_game_time") : NO_QTE_SENTINEL;
        qteHitStartGameTime = tag.contains("qte_hit_start_game_time") ? tag.getLong("qte_hit_start_game_time") : NO_QTE_SENTINEL;
        qteHitEndGameTime = tag.contains("qte_hit_end_game_time") ? tag.getLong("qte_hit_end_game_time") : NO_QTE_SENTINEL;
    }
}
