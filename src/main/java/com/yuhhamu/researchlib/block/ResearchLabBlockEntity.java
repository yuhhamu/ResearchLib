package com.yuhhamu.researchlib.block;

import com.mojang.datafixers.util.Either;
import com.yuhhamu.researchlib.core.data.ResearchConversion;
import com.yuhhamu.researchlib.core.pack.PackItemHandler;
import com.yuhhamu.researchlib.core.pack.PackWear;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchLabTier;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.module.ModifierKey;
import com.yuhhamu.researchlib.core.module.ResearchModuleEffect;
import com.yuhhamu.researchlib.core.progress.ResearchEtaTracker;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchWork;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.item.ResearchModuleItem;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The research lab block (design doc ﾂｧ6.3/ﾂｧ6.7/ﾂｧ7). Implementation note (not spec'd in the design
 * doc): a placed lab's research "scope" is resolved from whichever player placed it (see
 * {@link ResearchLabBlock#setPlacedBy}) and stored on the block entity; labs placed without a
 * tracked placer (e.g. via {@code /setblock}) stay idle until a player right-clicks them once
 * scope-assignment UI exists.
 */
public class ResearchLabBlockEntity extends BlockEntity implements MenuProvider {

    /** Fallback used only if the placed block's own tier id is missing from loaded data (ﾂｧ7.5). */
    private static ResearchLabTier fallbackTier(ResourceLocation labTierId) {
        return new ResearchLabTier(labTierId, 0, 1, 20L, 10000L, 1, 20L, 200);
    }

    private final ResourceLocation labTierId;
    private UUID scopeKey;
    private List<ResourceLocation> conversionOrder = List.of();
    /** §53 (2026-09-08): per-input-slot accepted-item matcher, index-aligned with
     * {@link #conversionOrder}. Server-side it is rebuilt from {@code research_conversion} data in
     * {@link #rebuildInputSlots()}; client-side it arrives through the menu open buffer
     * ({@link #applyClientSlotLayout}), because the client has no {@link ResearchDataManager}
     * content at all on a dedicated server. Drives {@link #isValidInput}. */
    private List<Either<ResourceLocation, TagKey<Item>>> inputSlotFilters = List.of();
    /** §83 (2026-12-03, 要望「研究所のスロットを動的にすべてのサイエンスパックの分作成する」): since
     * §83 the lab has a slot for EVERY loaded science pack, not only the ones its tier accepts, so the
     * player can see the whole set and which packs this lab cannot take. Index-aligned with
     * {@link #conversionOrder}; {@code false} = the pack's tier is above {@code max_input_science_pack_tier}
     * and the slot refuses it. Server-side it comes from data, client-side from the menu open buffer. */
    private boolean[] inputSlotAllowed = new boolean[0];
    private ItemStackHandler inputSlots = new ItemStackHandler(0);
    private int[] slotProgress = new int[0];
    // §74 (2026-09-28): `scienceCycleTicks` - this lab's PRIVATE elapsed-ticks counter for the
    // current synchronized cycle - is gone, and with it `lastProcessedNodeId`/`lastProcessedLevel`,
    // whose only job was to throw that counter away whenever the queue head or level changed. The
    // elapsed work now lives in the scope's shared pool (ScopeProgress.scienceWork, keyed by node),
    // so two labs on the same research fill one bar instead of racing two private timers, and
    // switching research banks the partial progress against the node it belongs to instead of
    // discarding it. See design doc §74 and ResearchWork.
    /** §43 (2026-08-19): speed-module-adjusted tick length of the currently processing
     * {@code science_pack_cost} cycle, recomputed every tick by {@link #tickScienceSync} (even while
     * paused waiting for packs, so the GUI progress bar's denominator stays accurate) and reset to
     * {@code 0} whenever the lab isn't in science-sync mode at all. §74: this is now purely
     * informational - it is what this lab's own speed makes one cycle cost, reported to the ETA
     * tracker and shown in the GUI as "this machine's speed". The progress bars themselves are
     * driven by the scope's shared work pool, which is measured in BASE ticks and therefore
     * identical on every machine. Mirrored to the client via {@link #scienceProgressData}. */
    private int scienceCycleEffectiveTicks = 0;

    /**
     * §84 (2026-12-03, 要望「研究所内部に取り込んで消費する形から、スタックの先頭から耐久を減少させて
     * 消費する形にします」): §75's prepaid charge ({@code chargedWork} / {@code chargedPacks} /
     * {@code chargedItems} / {@code chargedNodeId} ...) is gone. The lab no longer takes a pack into
     * itself when a cycle starts; it wears the TOP pack of each required slot down tick by tick
     * ({@link PackWear}), and a pack only leaves the slot once it is used up. Nothing is forfeit on a
     * research switch any more - the wear stays on the pack, and a half-used pack is half a pack for
     * whatever is researched next.
     *
     * <p>This list only exists for saves written before §84: the packs such a save had prepaid are
     * put back into the slots (worn by however much of the cycle had been spent) on the first server
     * tick, or dropped if they no longer fit.</p>
     */
    private List<ItemStack> legacyChargeReturn = List.of();
    /**
     * §84: what {@link #productivityWork} was earned FOR. The bank is measured in work units of one
     * specific cycle length, so a change of node, level or cycle length empties it (§81 [2]) - these
     * three used to be the prepaid charge's tags and are now the bank's own.
     */
    @Nullable
    private ResourceLocation productivityNodeId = null;
    private int productivityLevel = 0;
    private long productivityUnitWork = 0L;
    /** §84: how far the pack currently being worn down is used, in permille - the GUI's cycle figure.
     * Recomputed every tick from the first required slot's top pack. */
    private int currentWearPermille = 0;

    /**
     * §75 (実機FAIL「全研究所に生産性モジュールの表示が出ている」): this lab's <b>own</b> productivity
     * bank. §74.1 kept it in {@code ScopeProgress}, i.e. shared per node, so one lab with a module
     * lit the purple bar on every lab in the scope. Productivity is a property of the machine the
     * module is in, so the bank lives here and the GUI reads it from {@link #scienceProgressData}.
     * When it reaches one full cycle, that cycle is credited to the research free of packs.
     */
    private long productivityWork = 0L;
    private ItemStackHandler moduleSlots;
    private final EnergyStorage energyStorage;
    private final ItemStackHandler fuelSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() == Items.REDSTONE;
        }
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private int fuelBurnTicksRemaining = 0;
    /** Model animation (2026-09-10): set on every tick a cycle actually advanced; consumed by
     * {@link #updateActiveState} to drive the blockstate ACTIVE flag with a short hold time so a
     * momentary pack shortage does not flicker the core light. */
    private boolean progressedThisTick = false;
    private int activeHoldTicks = 0;
    private static final int ACTIVE_HOLD_TICKS = 20;
    /** The item ids currently sitting in the (non-empty) input slots, as last sent to clients; the
     * renderer draws one tinted ring holder per entry. Compared every tick, re-sent only on change. */
    private List<ResourceLocation> displayPackIds = List.of();
    private List<Item> clientDisplayPacks = List.of();
    // client-only ring motion state (see ResearchLabRenderer)
    private float clientRingAngle = 0f;
    private float clientRingSpeed = 0f;
    private double clientRingLastTime = -1;
    private int clientEnergyStored = 0;
    private int clientEnergyCapacity = 0;
    private int clientEnergyStoredHigh = 0;
    private int clientEnergyCapacityHigh = 0;
    private int clientFuelTicksLow = 0;
    private int clientFuelTicksHigh = 0;

    /**
     * §81 [12] (2026-10-31): every {@link ContainerData} value travels in a
     * {@code ClientboundContainerSetDataPacket}, whose payload is a <b>short</b>. The old code
     * "handled" that by clamping to {@link Short#MAX_VALUE}, which is not a fix but a different bug:
     * a lab tier with {@code power_capacity > 32767} (every tier above the first) reported a
     * saturated 32767/32767 and drew a permanently full energy bar, and the hover tooltip stated
     * those same wrong numbers as fact.
     *
     * <p>Each wide value is therefore split into two 15-bit halves and recombined client-side, which
     * keeps the exact figure the tooltip prints. The value is clamped to 2^30-1 (1.07e9 FE) first, so
     * both halves always fit in a POSITIVE short - {@code value >>> 15} of a full {@code int} would
     * not. Indices 0..2 keep their original meaning so nothing that reads them has to change; the
     * high halves are appended, and {@code addDataSlots} picks them up from {@link #getCount()}.</p>
     */
    private final ContainerData energyData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> low15(energyStorage.getEnergyStored());
                case 1 -> low15(energyStorage.getMaxEnergyStored());
                case 2 -> low15(fuelBurnTicksRemaining);
                case 3 -> high15(energyStorage.getEnergyStored());
                case 4 -> high15(energyStorage.getMaxEnergyStored());
                default -> high15(fuelBurnTicksRemaining);
            };
        }
        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> clientEnergyStored = value;
                case 1 -> clientEnergyCapacity = value;
                case 2 -> clientFuelTicksLow = value;
                case 3 -> clientEnergyStoredHigh = value;
                case 4 -> clientEnergyCapacityHigh = value;
                default -> clientFuelTicksHigh = value;
            }
        }
        @Override
        public int getCount() {
            return 6;
        }
    };

    /** §81 [12]: largest value the two-short split can carry (both halves stay a positive short). */
    private static final int MAX_SPLIT_VALUE = (1 << 30) - 1;

    /** §81 [12]: the low 15 bits of {@code value}, clamped into {@link #MAX_SPLIT_VALUE}. */
    private static int low15(int value) {
        return Math.max(0, Math.min(MAX_SPLIT_VALUE, value)) & 0x7FFF;
    }

    /** §81 [12]: the high 15 bits of {@code value}, clamped into {@link #MAX_SPLIT_VALUE}. */
    private static int high15(int value) {
        return (Math.max(0, Math.min(MAX_SPLIT_VALUE, value)) >>> 15) & 0x7FFF;
    }

    /** §81 [12]: inverse of {@link #low15}/{@link #high15}. */
    private static int join15(int low, int high) {
        return (Math.max(0, high) << 15) | (Math.max(0, low) & 0x7FFF);
    }

    /** §43 (2026-08-19), narrowed by §74: client sync for this lab's own speed-adjusted cycle
     * length. Index 0 is the only value left - §74 removed index 0's old occupant
     * ({@code scienceCycleTicks}), because the elapsed side of the bar is now read from the shared
     * pool rather than from this one machine. */
    private final ContainerData scienceProgressData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                // §81 [12]: scienceCycleEffectiveTicks reaches ResearchLevels.MAX_SCALED_TICKS
                // (72,000), far past a short - split like energyData, see its comment. Indices 1..3
                // are already 0..1000 permille / a flag and need no split.
                case 0 -> low15(scienceCycleEffectiveTicks);
                case 1 -> clientCyclePermille();
                case 2 -> clientProductivityPermille();
                case 3 -> hasProductivityModule() ? 1 : 0;
                default -> high15(scienceCycleEffectiveTicks);
            };
        }
        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> clientCycleTicksLow = value;
                case 1 -> clientCyclePermille = value;
                case 2 -> clientProductivityPermille = value;
                case 3 -> clientHasProductivity = value != 0;
                default -> clientCycleTicksHigh = value;
            }
        }
        @Override
        public int getCount() {
            return 5;
        }
    };

    // §81 [12]: client-side halves of scienceCycleEffectiveTicks. Kept apart from the server-side
    // field so a half-applied sync can never be read back as an authoritative server value.
    private int clientCycleTicksLow = 0;
    private int clientCycleTicksHigh = 0;

    /**
     * §81 [6] (2026-10-31): no longer {@code final}. {@link LazyOptional#of} memoizes the first value
     * its supplier returns, so after {@link #rebuildInputSlots()} swapped {@link #inputSlots} for a
     * new instance this capability kept handing out the <b>orphaned old handler</b> - a hopper or an
     * AE2 export bus kept inserting into a handler the lab no longer reads, i.e. the items vanished.
     * It is invalidated and rebuilt together with the handler now.
     */
    private LazyOptional<IItemHandler> inputSlotsCap = LazyOptional.of(() -> inputSlots);
    /** §81 [22]: the {@code research_conversion} map instance {@link #rebuildInputSlots()} last ran
     * against. {@code AbstractCodecReloadListener} installs a brand-new immutable {@link Map} on
     * every data reload, so a reference comparison is an exact "has the data changed" test - the same
     * trick {@code ResearchDataManager#graph()} uses. Before this the whole stream/filter/sort/collect
     * ran once per lab per TICK. */
    @Nullable
    private Map<ResourceLocation, ResearchConversion> lastConversionsRef = null;
    /** §83: the {@code research_lab_tier} map instance the slot layout was last computed against. The
     * per-slot "accepted by this tier" flags depend on it, so a reload that only edits
     * {@code max_input_science_pack_tier} has to recompute them as well. */
    @Nullable
    private Map<ResourceLocation, ResearchLabTier> lastLabTiersRef = null;
    // Not initialized inline: it captures energyStorage, which is only assigned in the constructor
    // body (its capacity depends on the tier data resolved from labTierId), so field-initializer
    // order would make it observe an unassigned blank final. Assigned at the end of the constructor
    // instead (see below).
    private final LazyOptional<net.minecraftforge.energy.IEnergyStorage> energyCap;

    public ResearchLabBlockEntity(BlockPos pos, BlockState state, ResourceLocation labTierId) {
        super(ModBlockEntities.RESEARCH_LAB.get(), pos, state);
        this.labTierId = labTierId;
        ResearchLabTier tier = labTier();
        this.moduleSlots = createModuleHandler(tier.moduleSlots());
        this.energyStorage = new EnergyStorage((int) Math.min(tier.powerCapacity(), Integer.MAX_VALUE));
        this.energyCap = LazyOptional.of(() -> energyStorage);
        rebuildInputSlots();
    }

    private ResearchLabTier labTier() {
        ResearchLabTier tier = ResearchDataManager.labTiers().get(labTierId);
        return tier != null ? tier : fallbackTier(labTierId);
    }

    /** Recomputes the input slot layout from currently loaded {@code research_conversion} data (ﾂｧ6.7). */
    public void rebuildInputSlots() {
        // §81 [22] (2026-10-31): short-circuit unless the research_conversion map INSTANCE changed,
        // i.e. unless data was actually (re)loaded. AbstractCodecReloadListener installs a brand-new
        // immutable Map on every reload, so a reference comparison is an exact "has the data
        // changed" test - the same trick ResearchDataManager#graph() uses. tickServer called this
        // unconditionally for every lab on every tick, i.e. a stream+filter+sorted+collect over
        // every loaded conversion 20 times a second per lab.
        Map<ResourceLocation, ResearchConversion> conversions = ResearchDataManager.conversions();
        Map<ResourceLocation, ResearchLabTier> labTiers = ResearchDataManager.labTiers();
        if (conversions == lastConversionsRef && labTiers == lastLabTiersRef
                && inputSlots.getSlots() == conversionOrder.size()) {
            return;
        }
        this.lastConversionsRef = conversions;
        this.lastLabTiersRef = labTiers;
        ResearchLabTier tier = labTier();
        // §83: one slot per loaded science pack, whatever this lab's tier - packs above the tier get
        // a slot that refuses them (see inputSlotAllowed) instead of no slot at all. Ordered by pack
        // tier first (primitive .. netherite, the order the player meets them), then by id.
        List<ResourceLocation> ids = conversions.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceLocation, ResearchConversion> e) -> e.getValue().tier())
                        .thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        boolean[] allowed = new boolean[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            allowed[i] = conversions.get(ids.get(i)).tier() <= tier.maxInputSciencePackTier();
        }
        this.inputSlotAllowed = allowed;
        // §53: recomputed unconditionally (even when the id list itself is unchanged) so a /reload
        // that only edits a conversion's `input` still refreshes what each slot accepts.
        List<Either<ResourceLocation, TagKey<Item>>> filters = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            filters.add(conversions.get(id).input());
        }
        this.inputSlotFilters = List.copyOf(filters);
        if (ids.equals(conversionOrder) && inputSlots.getSlots() == ids.size()) {
            return;
        }
        // §81 [7] (2026-10-31): the contents are re-mapped BY CONVERSION ID, not by slot index.
        // The old `for (i < min(oldSlots, newSlots)) set(i, old.get(i))` copy assumed the two layouts
        // were index-compatible, which they are not: the ids are sorted, so removing one
        // research_conversion silently deleted whatever sat in the LAST slot, and adding one in the
        // middle shifted every pack after it into another pack's slot (where isItemValid then
        // refused the player's own attempt to put it back). An item whose conversion is gone
        // entirely has nowhere to go and is dropped rather than deleted.
        ItemStackHandler newHandler = createInputHandler(ids.size());
        List<ItemStack> homeless = new ArrayList<>();
        int[] newProgress = new int[ids.size()];
        for (int oldIndex = 0; oldIndex < inputSlots.getSlots(); oldIndex++) {
            int newIndex = oldIndex < conversionOrder.size() ? ids.indexOf(conversionOrder.get(oldIndex)) : -1;
            ItemStack stack = inputSlots.getStackInSlot(oldIndex);
            if (newIndex >= 0) {
                newHandler.setStackInSlot(newIndex, stack);
                if (oldIndex < slotProgress.length) {
                    newProgress[newIndex] = slotProgress[oldIndex];
                }
            } else if (!stack.isEmpty()) {
                homeless.add(stack);
            }
        }
        this.inputSlots = newHandler;
        this.conversionOrder = ids;
        this.slotProgress = newProgress;
        // §81 [6]: start handing out the NEW handler - see the inputSlotsCap field comment.
        this.inputSlotsCap.invalidate();
        this.inputSlotsCap = LazyOptional.of(() -> inputSlots);
        if (!homeless.isEmpty()) {
            dropStacks(homeless);
        }
        setChanged();
    }

    /**
     * §81 [5]/[7]: drops {@code stacks} at this block's position, server-side only. Used both when a
     * data reload leaves an item with no slot to live in and when the block itself is removed.
     */
    private void dropStacks(List<ItemStack> stacks) {
        if (level == null || level.isClientSide) {
            return;
        }
        SimpleContainer bag = new SimpleContainer(stacks.size());
        for (int i = 0; i < stacks.size(); i++) {
            bag.setItem(i, stacks.get(i));
        }
        Containers.dropContents(level, worldPosition, bag);
    }

    private ItemStackHandler createInputHandler(int size) {
        // §84: a PackItemHandler, so wear-carrying packs merge into (and split out of) the slots
        // without losing or duplicating their wear.
        return new PackItemHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }

            /** §53: before this override, {@code inputSlots} accepted anything from the GUI or a
             * hopper - combined with the old "slot is non-empty" satisfaction test that meant a
             * stack of cobblestone completed research. */
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return isValidInput(slot, stack);
            }
        };
    }

    private ItemStackHandler createModuleHandler(int size) {
        return new ItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }

            /**
             * §81 [18] (2026-10-31): a module slot took literally any item. {@code max_module_tier}
             * existed in {@code research_lab_tier} data and was referenced by nothing at all, so a T3
             * module worked in a T1 lab; and because {@link #computeModuleEffects()} only ever looks
             * at {@code getStackInSlot(i)} once, a stack of 64 modules did the work of one while
             * costing the player 64.
             */
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return isValidModule(stack);
            }

            /** §81 [18]: one module per slot, Factorio-style - so inserting a stack leaves the rest
             * on the cursor / in the hopper instead of swallowing 63 modules for no effect. */
            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
    }

    /**
     * §81 [18] / §87: is {@code stack} a module? Any ResearchLib module goes into any lab.
     *
     * <p>§87 (2026-12-03, ユーザー要望「モジュールの制限はなくし」): the §81 [18] tier check
     * ({@code module.tier() <= labTier().maxModuleTier()}) is gone - a T3 module works in a T1 lab.
     * {@code max_module_tier} stays in the {@code research_lab_tier} codec so existing datapacks still
     * load, but nothing reads it. The one-module-per-slot limit ({@code getSlotLimit} = 1) stays: a
     * stack in one slot never did more than one module.</p>
     */
    private boolean isValidModule(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof ResearchModuleItem;
    }

    /** §53: an input slot only accepts the science pack item/tag its own {@code research_conversion}
     * declares as {@code input}. Returns {@code false} for a slot with no known matcher, which on a
     * client that never received the layout means "reject" rather than "silently allow a desync". */
    private boolean isValidInput(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (slot < 0 || slot >= inputSlotFilters.size() || !isInputSlotAllowed(slot)) {
            return false;
        }
        return ResearchConversion.matches(inputSlotFilters.get(slot), stack);
    }

    /** §83: does this lab's tier accept the pack of input slot {@code slot}? */
    public boolean isInputSlotAllowed(int slot) {
        return slot >= 0 && slot < inputSlotAllowed.length && inputSlotAllowed[slot];
    }

    /**
     * §53 (2026-09-08): writes this lab's authoritative slot layout into the menu open buffer -
     * see {@link #applyClientSlotLayout} for why a remote client can't derive it itself.
     * Server-side only; called from {@code ResearchLabBlock#use}.
     */
    public void writeClientSlotLayout(FriendlyByteBuf buf) {
        rebuildInputSlots(); // guarantees conversionOrder and inputSlotFilters are in lockstep
        buf.writeVarInt(conversionOrder.size());
        for (int i = 0; i < conversionOrder.size(); i++) {
            buf.writeResourceLocation(conversionOrder.get(i));
            ResearchConversion.writeInput(buf, inputSlotFilters.get(i));
            buf.writeBoolean(isInputSlotAllowed(i)); // §83
        }
        buf.writeVarInt(moduleSlots.getSlots());
    }

    /**
     * §53 (2026-09-08, dedicated-server fix): applies the layout written by
     * {@link #writeClientSlotLayout}. {@link ResearchDataManager}'s maps are filled by
     * {@code AddReloadListenerEvent}, which only ever fires server-side, so on a dedicated server
     * the client's copy of this block entity used to resolve zero conversions (0 input slots) and
     * the {@link #fallbackTier} module count - {@code ResearchLabMenu} then built a slot list that
     * did not match the server's, shifting every slot index. Singleplayer never showed this because
     * both "sides" share the same static maps.
     */
    public void applyClientSlotLayout(List<ResourceLocation> ids,
                                      List<Either<ResourceLocation, TagKey<Item>>> filters,
                                      boolean[] allowed,
                                      int moduleSlotCount) {
        if (level != null && !level.isClientSide) {
            return; // server-side data is authoritative - never overwrite it from a buffer
        }
        this.conversionOrder = List.copyOf(ids);
        this.inputSlotFilters = List.copyOf(filters);
        this.inputSlotAllowed = allowed.clone();
        if (inputSlots.getSlots() != ids.size()) {
            this.inputSlots = createInputHandler(ids.size());
            this.slotProgress = new int[ids.size()];
        }
        if (moduleSlots.getSlots() != moduleSlotCount) {
            this.moduleSlots = createModuleHandler(moduleSlotCount);
        }
    }

    public void setScopeKey(UUID scopeKey) {
        this.scopeKey = scopeKey;
        setChanged();
    }

    /**
     * §81 [17] (2026-10-31): adopts {@code candidate} as this lab's research scope if it has none
     * yet, and reports whether it did.
     *
     * <p>{@link #tickServer} returns immediately on a {@code null} {@code scopeKey}, which the class
     * Javadoc already described as "stays idle until a player right-clicks it once scope-assignment
     * UI exists" - except nothing ever picked the scope up on right-click, so a lab placed by
     * {@code /setblock}, by a Create contraption or by a fake player was permanently dead: no power
     * drawn, no packs consumed, no explanation anywhere. Opening the GUI now assigns the opener's
     * scope, which is the least surprising reading of "whose research is this lab working on".</p>
     *
     * @return {@code true} if this call set the scope (i.e. the lab was unassigned until now)
     */
    public boolean adoptScopeKeyIfUnset(UUID candidate) {
        if (scopeKey != null || candidate == null) {
            return false;
        }
        setScopeKey(candidate);
        return true;
    }

    /** §81 [17]: the research scope this lab contributes to, or {@code null} if it has none. */
    @Nullable
    public UUID scopeKey() {
        return scopeKey;
    }

    /**
     * §81 [5] (2026-10-31): everything a broken lab should give back. Neither {@code onRemove} nor
     * {@code getDrops} was overridden anywhere in the mod and the loot table lists only the block
     * item, so moving a lab destroyed its modules (T3 modules are expensive), its inserted science
     * packs, its redstone fuel and its §75 prepaid pack set - silently, every time.
     *
     * <p>§84: partly-used packs are ordinary contents of their slots now (the wear travels with
     * them); only a pre-§84 save's not-yet-returned prepaid packs are added separately.</p>
     */
    public List<ItemStack> contentsForDrop() {
        List<ItemStack> drops = new ArrayList<>();
        for (int i = 0; i < inputSlots.getSlots(); i++) {
            ItemStack stack = inputSlots.getStackInSlot(i);
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ItemStack stack = moduleSlots.getStackInSlot(i);
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        ItemStack fuel = fuelSlot.getStackInSlot(0);
        if (!fuel.isEmpty()) {
            drops.add(fuel.copy());
        }
        // §84: a pre-§84 save's prepaid packs that have not been put back yet.
        legacyChargeReturn.forEach(stack -> {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        });
        return drops;
    }

    public List<ResourceLocation> conversionOrder() {
        return conversionOrder;
    }

    public ItemStackHandler inputSlots() {
        return inputSlots;
    }

    public ItemStackHandler moduleSlots() {
        return moduleSlots;
    }

    public EnergyStorage energyStorage() {
        return energyStorage;
    }

    public ItemStackHandler fuelSlot() {
        return fuelSlot;
    }

    public ContainerData energyData() {
        return energyData;
    }

    public ContainerData scienceProgressData() {
        return scienceProgressData;
    }

    public int scienceCycleEffectiveTicks() {
        // §81 [12]: client-side the value arrives as two 15-bit halves - see energyData's comment.
        return isClient() ? join15(clientCycleTicksLow, clientCycleTicksHigh) : scienceCycleEffectiveTicks;
    }

    /** §81 [12]: are we the client-side copy of this block entity? */
    private boolean isClient() {
        return level != null && level.isClientSide;
    }

    // §75: client-side mirrors of the three per-machine figures the GUI draws. Server-side the
    // getters below recompute them from the authoritative fields; client-side the ContainerData
    // setters above fill these, and the getters are never called.
    private int clientCyclePermille = 0;
    private int clientProductivityPermille = 0;
    private boolean clientHasProductivity = false;

    /** §75: how far into ITS OWN current cycle this lab is, in permille - the bar under each
     * science-pack slot. Prepaid work counts down, so the fraction spent is what is drawn. */
    private int clientCyclePermille() {
        return currentWearPermille; // §84: the wear of the pack being used, not a prepaid charge
    }

    /** §75: this lab's productivity bank, in permille of one cycle - the magenta bar. */
    private int clientProductivityPermille() {
        if (productivityWork <= 0 || lastUnitWork <= 0) {
            return 0;
        }
        return (int) Math.min(1000L, productivityWork * 1000L / lastUnitWork);
    }

    /** §75: whether a productivity module is actually installed here - what decides if the magenta
     * bar is drawn at all (an empty bank is not the same as "no module"). */
    private boolean hasProductivityModule() {
        return computeModuleEffects().productivityBonus() > 0;
    }

    /** §75: the cycle length the two permille figures above are measured against, recomputed each
     * tick alongside {@link #scienceCycleEffectiveTicks}. */
    private long lastUnitWork = 0L;

    /** §75: client-side accessors for {@code ResearchLabScreen}'s three per-machine bars. */
    public int cyclePermille() {
        return clientCyclePermille;
    }

    public int productivityPermille() {
        return clientProductivityPermille;
    }

    public boolean hasProductivity() {
        return clientHasProductivity;
    }

    public int fuelBurnTicksRemaining() {
        return isClient() ? join15(clientFuelTicksLow, clientFuelTicksHigh) : fuelBurnTicksRemaining; // §81 [12]
    }

    public int fuelBurnTicksTotal() {
        return labTier().redstoneBurnTicks();
    }

    public int clientEnergyStored() {
        return join15(clientEnergyStored, clientEnergyStoredHigh); // §81 [12]
    }

    public int clientEnergyCapacity() {
        return join15(clientEnergyCapacity, clientEnergyCapacityHigh); // §81 [12]
    }

    private record ModuleEffects(double speedMultiplier, double productivityBonus, double powerMultiplier) {
    }

    /** Stacking formula from design doc ﾂｧ7.4. */
    private ModuleEffects computeModuleEffects() {
        double speedBonus = 0;
        double speedPowerBonus = 0;
        double productivityBonus = 0;
        double productivitySpeedPenalty = 0;
        double productivityPowerBonus = 0;
        double efficiencyPowerReduction = 0;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ItemStack stack = moduleSlots.getStackInSlot(i);
            if (!(stack.getItem() instanceof ResearchModuleItem moduleItem)) {
                continue;
            }
            ResearchModuleEffect effect = moduleItem.effect();
            if (effect == null) {
                continue;
            }
            Map<ModifierKey, Double> contributions = effect.contributionsForTier(moduleItem.tier());
            speedBonus += contributions.getOrDefault(ModifierKey.SPEED_BONUS, 0.0);
            speedPowerBonus += contributions.getOrDefault(ModifierKey.SPEED_POWER_BONUS, 0.0);
            productivityBonus += contributions.getOrDefault(ModifierKey.PRODUCTIVITY_BONUS, 0.0);
            productivitySpeedPenalty += contributions.getOrDefault(ModifierKey.PRODUCTIVITY_SPEED_PENALTY, 0.0);
            productivityPowerBonus += contributions.getOrDefault(ModifierKey.PRODUCTIVITY_POWER_BONUS, 0.0);
            efficiencyPowerReduction += contributions.getOrDefault(ModifierKey.EFFICIENCY_POWER_REDUCTION, 0.0);
        }
        double speedMultiplier = Math.max(0.2, 1 + speedBonus - productivitySpeedPenalty);
        double powerMultiplier = Math.max(0.2, 1 + speedPowerBonus + productivityPowerBonus - efficiencyPowerReduction);
        return new ModuleEffects(speedMultiplier, productivityBonus, powerMultiplier);
    }

    private void tickPowerGeneration() {
        if (energyStorage.getEnergyStored() >= energyStorage.getMaxEnergyStored()) {
            return;
        }
        if (fuelBurnTicksRemaining <= 0) {
            ItemStack fuel = fuelSlot.getStackInSlot(0);
            if (fuel.isEmpty()) {
                return;
            }
            if (fuel.getItem() != Items.REDSTONE) {
                return;
            }
            fuel.shrink(1);
            fuelBurnTicksRemaining = Math.max(1, labTier().redstoneBurnTicks());
            setChanged();
        }
        long rate = labTier().redstoneFePerTick();
        int produced = (int) Math.min(rate, (long) Integer.MAX_VALUE);
        energyStorage.receiveEnergy(produced, false);
        fuelBurnTicksRemaining--;
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ResearchLabBlockEntity be) {
        if (!level.isClientSide) {
            be.progressedThisTick = false;
            be.tickServer((ServerLevel) level);
            be.updateActiveState(level, pos);
            be.syncDisplayPacks(level, pos);
        }
    }

    /** Flips the blockstate ACTIVE flag to match whether research advanced recently (2026-09-10 model animation). */
    private void updateActiveState(Level level, BlockPos pos) {
        if (progressedThisTick) {
            activeHoldTicks = ACTIVE_HOLD_TICKS;
        } else if (activeHoldTicks > 0) {
            activeHoldTicks--;
        }
        boolean desired = activeHoldTicks > 0;
        BlockState current = level.getBlockState(pos);
        if (current.getBlock() instanceof ResearchLabBlock && current.getValue(ResearchLabBlock.ACTIVE) != desired) {
            level.setBlock(pos, current.setValue(ResearchLabBlock.ACTIVE, desired), Block.UPDATE_CLIENTS);
        }
    }

    /** Re-sends the inserted-pack list to clients whenever it changes (2026-09-10: ring holders show the actual packs). */
    private void syncDisplayPacks(Level level, BlockPos pos) {
        List<ResourceLocation> ids = new ArrayList<>();
        for (int i = 0; i < inputSlots.getSlots(); i++) {
            ItemStack stack = inputSlots.getStackInSlot(i);
            if (!stack.isEmpty()) {
                ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (ids.equals(displayPackIds)) {
            return;
        }
        displayPackIds = List.copyOf(ids);
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
    }

    /** Client-side: the packs to show on the ring, in slot order. */
    public List<Item> clientDisplayPacks() {
        return clientDisplayPacks;
    }

    public float clientRingAngle() {
        return clientRingAngle;
    }

    public float clientRingSpeed() {
        return clientRingSpeed;
    }

    public double clientRingLastTime() {
        return clientRingLastTime;
    }

    public void setClientRingMotion(float angle, float speed, double time) {
        this.clientRingAngle = angle;
        this.clientRingSpeed = speed;
        this.clientRingLastTime = time;
    }

    // --- client sync of the renderer-facing state (pack list only; ACTIVE travels in the blockstate) ---

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        displayPackIds.forEach(id -> ids.add(StringTag.valueOf(id.toString())));
        tag.put("display_packs", ids);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        // deliberately NOT load(tag): the update tag is a renderer-only subset and must not rebuild
        // the client's slot handlers that an open ResearchLabMenu is bound to
        ListTag ids = tag.getList("display_packs", Tag.TAG_STRING);
        List<Item> items = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(ids.getString(i));
            Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
            if (item != null && item != Items.AIR) {
                items.add(item);
            }
        }
        clientDisplayPacks = List.copyOf(items);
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

    private void tickServer(ServerLevel level) {
        tickPowerGeneration();
        rebuildInputSlots();
        returnLegacyCharge(); // §84: once, for a save written before §84
        if (scopeKey == null) {
            return;
        }
        ServerLevel overworld = level.getServer().overworld();
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> selectedOpt = progress.activeNode(); // §60: queue head = 研究中のノード
        // §74: no "the selected node changed, throw the in-flight cycle away" guard any more. There
        // is no in-flight cycle to throw away - this lab holds no progress of its own, it only ever
        // pumps work into the pool of whatever node the scope is researching at that instant.
        ResourceLocation currentNodeId = selectedOpt.orElse(null);
        int currentLevel = currentNodeId == null ? 0 : ResearchProgressStore.activeLevel(overworld, scopeKey, currentNodeId);
        if (selectedOpt.isEmpty()) {
            scienceCycleEffectiveTicks = 0; // §43: no selection, nothing for the GUI progress bar to show
            // §81 [2]/[4]: the research finished (or was dequeued) while this lab held a prepaid
            // cycle. §75 simply left it there - the 実機 inspect that showed `charged_work: 42000L`
            // on a lab whose queue was empty was exactly this state, stuck for good. Retire it:
            // untouched packs come back, a partly-spent charge is forfeit.
            clearScienceCharge();
            return; // §6.3: idle without a selected node, no power drawn
        }
        ResearchNode node = ResearchDataManager.nodes().get(selectedOpt.get());
        if (node == null) {
            scienceCycleEffectiveTicks = 0;
            clearScienceCharge(); // §81 [2]: the node's definition is gone - see above
            return;
        }
        // §60 (2026-09-08): the head of the queue is whatever the player put there - including a
        // node whose prerequisites are not met yet (they may drag one to the front deliberately,
        // and that explicit ordering is never rewritten behind their back). Such a node simply does
        // not progress: no pack is consumed, no power is drawn, and the tree GUI greys the card out
        // and says why. Checked here rather than only inside ResearchProgressStore so that the
        // packs in the slots are not consumed either.
        if (!ResearchProgressStore.prerequisitesMet(overworld, scopeKey, selectedOpt.get())) {
            scienceCycleEffectiveTicks = 0;
            clearScienceCharge(); // §81 [3]: a /research revoke mid-cycle no longer eats the prepayment
            return;
        }
        if (node.scienceCost().isPresent()) {
            tickScienceSync(overworld, selectedOpt.get(), node, currentLevel);
            return;
        }
        scienceCycleEffectiveTicks = 0; // §43: legacy currency-cost node, science progress bar not applicable
        clearScienceCharge(); // §81 [2]: a legacy currency node cannot spend a §75 science charge
        Set<ResourceLocation> neededCurrencies = node.cost().stream()
                .map(ResearchNode.CostEntry::currency)
                .collect(Collectors.toSet());

        boolean anyRelevant = false;
        for (int slot = 0; slot < inputSlots.getSlots(); slot++) {
            if (isRelevantSlot(slot, neededCurrencies)) {
                anyRelevant = true;
                break;
            }
        }
        if (!anyRelevant) {
            return; // ﾂｧ6.3/ﾂｧ6.7: no relevant packs inserted, stay idle
        }

        ModuleEffects effects = computeModuleEffects();
        ResearchLabTier tier = labTier();
        long rawPower = Math.round(tier.basePowerUsagePerTick() * effects.powerMultiplier());
        int powerDraw = (int) Math.min(rawPower, Integer.MAX_VALUE); // ﾂｧ7.4 safety clamp #2
        if (energyStorage.getEnergyStored() < powerDraw) {
            return; // energy-starved this tick
        }
        energyStorage.extractEnergy(powerDraw, false);

        boolean changed = false;
        for (int slot = 0; slot < inputSlots.getSlots(); slot++) {
            if (!isRelevantSlot(slot, neededCurrencies)) {
                continue;
            }
            ResearchConversion conversion = ResearchDataManager.conversions().get(conversionOrder.get(slot));
            int effectiveTicks = Math.max(1, Math.round(conversion.processingTicks() / (float) effects.speedMultiplier())); // ﾂｧ7.4 clamp #1
            slotProgress[slot]++;
            progressedThisTick = true; // 2026-09-10: legacy currency path also counts as "researching"
            if (slotProgress[slot] >= effectiveTicks) {
                slotProgress[slot] = 0;
                inputSlots.getStackInSlot(slot).shrink(1);
                long producedAmount = Math.round(conversion.amount() * (1 + effects.productivityBonus()));
                ResearchProgressStore.addCurrencyAndCheckUnlock(overworld, scopeKey, conversion.currency(), producedAmount);
                changed = true;
            }
        }
        if (changed) {
            NetworkHandler.syncToScope(overworld, scopeKey);
            setChanged();
        }
    }

    /**
     * §42 (2026-08-19), rewritten by §74 (2026-09-28): synchronized multi-pack processing for a
     * {@code science_pack_cost} node. Every pack in {@code sp.packs()} must simultaneously be
     * present in this lab's input slots before ANY progress is made ("揃うまで待機" - checked fresh
     * every tick, so removing a pack mid-cycle simply pauses progress rather than losing it).
     *
     * <p><b>What §74 changed.</b> The lab no longer runs a cycle timer of its own. Every tick it
     * simply pumps {@code speedMultiplier} worth of work (in {@link ResearchWork} units, so a 1.3x
     * speed module contributes exactly 1.3 base ticks rather than being rounded away) into the
     * scope's <b>shared</b> pool for the node being researched, and
     * {@link ResearchProgressStore#contributeScienceWork} tells it how many cycle boundaries that
     * contribution crossed - i.e. how many sets of packs it now owes. Consequences:</p>
     * <ul>
     *   <li>Ten labs fill one bar. Before §74 they each ran a private timer and only ever met at
     *       integer cycle boundaries, which is the "各研究所が進行度を完全に共有できていない" the
     *       user reported.</li>
     *   <li>Nothing is lost when the research changes: the work is banked against the node it was
     *       done for. Before §74 every lab discarded up to a full cycle at that moment (§53).</li>
     *   <li>The contribution is clamped to the level's remaining work, so the last cycle cannot be
     *       paid for several times over by labs finishing in the same tick.</li>
     *   <li>It is also clamped by this lab's own stock, so one tick can never cross more cycle
     *       boundaries than it has packs to pay for.</li>
     * </ul>
     *
     * <p>§74.1 (2026-09-28): the productivity module finally does something here. §42 left it
     * unapplied because "a currency amount produced per item" has no meaning in a cycle-counted
     * model; the shared pool gives it the Factorio meaning instead - productivity banks into its own
     * pool and buys whole cycles for free, consuming no packs. See
     * {@link ResearchProgressStore#contributeScienceWork}.</p>
     */
    private void tickScienceSync(ServerLevel overworld, ResourceLocation nodeId, ResearchNode node, int nodeLevel) {
        ResearchNode.ScienceProcessing sp = node.scienceCost().orElseThrow();
        // §53 (2026-09-08): resolve each required pack by matching the ACTUAL item held in some
        // input slot against that pack's research_conversion `input` (item id or tag), rather than
        // §42's "the slot at conversionOrder.indexOf(packId) happens to be non-empty" test. The old
        // test never looked at what the item was, so any item at all (cobblestone included) drove
        // research forward; it also disagreed with ResearchLabScreen's chip logic, which searches
        // every input slot for the pack item (conversionOrder is not synced to the client), so a
        // pack placed in "the wrong" slot showed a green chip while the server waited forever.
        // Searching all slots with a used-set keeps the two in agreement and makes conversionOrder
        // synchronization unnecessary.
        List<Integer> slots = new ArrayList<>(sp.packs().size());
        Set<Integer> usedSlots = new HashSet<>();
        boolean allMapped = true;
        for (ResourceLocation packId : sp.packs()) {
            ResearchConversion conversion = ResearchDataManager.conversions().get(packId);
            int found = -1;
            if (conversion != null) {
                for (int i = 0; i < inputSlots.getSlots(); i++) {
                    if (usedSlots.contains(i) || !isInputSlotAllowed(i)) {
                        continue; // one physical stack can only satisfy one required pack (§83: in an accepted slot)
                    }
                    if (conversion.matches(inputSlots.getStackInSlot(i))) {
                        found = i;
                        break;
                    }
                }
            }
            if (found < 0) {
                allMapped = false; // required pack absent (or unknown/not accepted by this lab's tier)
                break;
            }
            usedSlots.add(found);
            slots.add(found);
        }

        // §43 (2026-08-19): computed up front (before any early return below) and mirrored via
        // scienceProgressData so ResearchLabScreen's progress bar denominator is accurate even while
        // paused waiting for packs - only the numerator (scienceCycleTicks) advances conditionally.
        ModuleEffects effects = computeModuleEffects();
        // §71 (F-7): the cycle length is the CURRENT LEVEL's, which for a node without `levels` is
        // just sp.processingTicks() - so this is behaviour-identical for every pre-§71 node.
        int levelledTicks = Math.max(1, node.effectiveProcessingTicks(nodeLevel));
        this.scienceCycleEffectiveTicks = Math.max(1, Math.round(levelledTicks / (float) effects.speedMultiplier()));

        // §69 (F-4): the power figure is computed before the "are all packs present" gate now - it
        // has no side effects, and the estimator needs to know whether this lab is genuinely able to
        // work this tick (packs AND power), not merely that it is assigned to the node.
        ResearchLabTier tier = labTier();
        long rawPower = Math.round(tier.basePowerUsagePerTick() * effects.powerMultiplier());
        int powerDraw = (int) Math.min(rawPower, Integer.MAX_VALUE);
        boolean powered = energyStorage.getEnergyStored() >= powerDraw;

        // §69 (F-4): report to the completion estimator every tick, INCLUDING the stalled case.
        // A lab that is out of packs is reported as present-but-not-supplied so the HUD can say
        // "3 labs, 1 stalled" while excluding it from the speed the estimate divides by.
        // §84: no prepaid charge any more - a lab is supplied exactly when every pack is in a slot.
        ResearchEtaTracker.report(scopeKey, (ServerLevel) this.level, worldPosition, nodeId,
                scienceCycleEffectiveTicks, allMapped && powered, effects.productivityBonus());
        // §84: nothing is ever held "in flight" inside the machine now.
        ResearchEtaTracker.updateInFlight(scopeKey, (ServerLevel) this.level, worldPosition, 0L);

        long unit = ResearchWork.unitWork(levelledTicks);
        this.lastUnitWork = unit;
        this.currentWearPermille = slots.isEmpty() ? 0
                : (int) (PackWear.get(inputSlots.getStackInSlot(slots.get(0))) * 1000L / PackWear.SCALE);

        // §81 [2] / §84: the productivity bank is measured in work units of one cycle length, so a
        // change of node, level or cycle length empties it.
        if (!nodeId.equals(productivityNodeId) || nodeLevel != productivityLevel || unit != productivityUnitWork) {
            productivityWork = 0L;
            productivityNodeId = nodeId;
            productivityLevel = nodeLevel;
            productivityUnitWork = unit;
            setChanged();
        }
        if (productivityWork > unit) {
            productivityWork = unit; // §81 [2]: never worth more than the one cycle it stands for
            setChanged();
        }

        if (!allMapped || !powered) {
            return; // waiting for packs or power - nothing is worn, nothing is lost
        }

        // One tick of work at this lab's speed, capped by what the packs in the slots can still pay
        // for (§84: every required pack wears in lockstep, so the scarcest one sets the cap).
        long contribution = Math.max(1L, Math.round(effects.speedMultiplier() * ResearchWork.SCALE));
        for (int idx : slots) {
            contribution = Math.min(contribution, PackWear.availableWork(inputSlots.getStackInSlot(idx), unit));
        }
        if (contribution <= 0) {
            return;
        }
        energyStorage.extractEnergy(powerDraw, false);
        progressedThisTick = true; // 2026-09-10: drives the blockstate ACTIVE flag / ring animation

        // §75: the productivity module banks into THIS machine's pool and cashes out one whole free
        // cycle at a time - no packs are worn for it, which is the entire point of the bonus.
        long freeWork = 0L;
        double productivityBonus = effects.productivityBonus();
        if (productivityBonus > 0) {
            productivityWork += Math.max(1L, Math.round(effects.speedMultiplier() * productivityBonus * ResearchWork.SCALE));
            if (productivityWork >= unit) {
                freeWork = unit;
                productivityWork -= unit;
            }
        }

        // §81 [3]: bill only what the shared pool actually took. §84: the bill is now wear on the top
        // pack of every required slot, rounded up so a pack never pays for less than it was credited
        // with. A contribution the pool clamped away (another machine finished the research this
        // tick, the last cycle's remainder, ...) costs nothing at all - which also retires §81 [4]'s
        // "ten labs prepay ten sets for the last cycle" problem: there is no prepayment to waste.
        ResearchProgressStore.WorkResult result = ResearchProgressStore.contributeScienceWork(
                overworld, scopeKey, nodeId, nodeLevel, contribution, freeWork);
        long wear = PackWear.wearFor(result.absorbedWork(), unit);
        if (wear > 0) {
            for (int idx : slots) {
                inputSlots.setStackInSlot(idx, PackWear.consume(inputSlots.getStackInSlot(idx), wear));
            }
        }
        productivityWork += freeWork - result.absorbedFreeWork();
        // §81 [1]: completion/level-up/queue changes are broadcast by ResearchProgressStore itself;
        // this one only covers the mid-research cycle notches that change no queue.
        if (result.boundariesCrossed() > 0) {
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
        setChanged();
    }

    /**
     * §84: forgets the productivity bank's target, used on every path where this lab has no §42
     * science target at all any more (queue emptied, node deleted, prerequisite revoked, a legacy
     * currency node at the head). Cheap no-op on an idle lab. (Before §84 this also retired the
     * prepaid charge; there is none now - partly-used packs simply stay worn in their slots.)
     */
    private void clearScienceCharge() {
        currentWearPermille = 0;
        if (productivityWork <= 0 && productivityNodeId == null) {
            return;
        }
        productivityWork = 0L;
        productivityNodeId = null;
        productivityLevel = 0;
        productivityUnitWork = 0L;
        lastUnitWork = 0L;
        setChanged();
    }

    /** §84: puts a pre-§84 save's prepaid packs back into the slots (worn), dropping what no longer fits. */
    private void returnLegacyCharge() {
        if (legacyChargeReturn.isEmpty() || level == null || level.isClientSide) {
            return;
        }
        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack stack : legacyChargeReturn) {
            ItemStack remainder = stack.copy();
            for (int slot = 0; slot < inputSlots.getSlots() && !remainder.isEmpty(); slot++) {
                remainder = inputSlots.insertItem(slot, remainder, false);
            }
            if (!remainder.isEmpty()) {
                leftovers.add(remainder);
            }
        }
        legacyChargeReturn = List.of();
        if (!leftovers.isEmpty()) {
            dropStacks(leftovers);
        }
        setChanged();
    }

    private boolean isRelevantSlot(int slot, Set<ResourceLocation> neededCurrencies) {
        ItemStack stack = inputSlots.getStackInSlot(slot);
        if (stack.isEmpty() || !isInputSlotAllowed(slot)) {
            return false;
        }
        ResearchConversion conversion = ResearchDataManager.conversions().get(conversionOrder.get(slot));
        return conversion != null && neededCurrencies.contains(conversion.currency());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.research_lib.research_lab");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ResearchLabMenu(containerId, inventory, this);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return inputSlotsCap.cast();
        }
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        inputSlotsCap.invalidate();
        energyCap.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("input_slots", inputSlots.serializeNBT());
        tag.put("module_slots", moduleSlots.serializeNBT());
        tag.put("energy", energyStorage.serializeNBT());
        tag.put("fuel_slot", fuelSlot.serializeNBT());
        tag.putInt("fuel_burn_ticks", fuelBurnTicksRemaining);
        if (scopeKey != null) {
            tag.putUUID("scope_key", scopeKey);
        }
        ListTag ids = new ListTag();
        conversionOrder.forEach(id -> ids.add(StringTag.valueOf(id.toString())));
        tag.put("conversion_order", ids);
        tag.putIntArray("slot_progress", slotProgress);
        tag.putLong("productivity_work", productivityWork); // §75
        // §84: the productivity bank's target (these used to tag §75's prepaid charge).
        if (productivityNodeId != null) {
            tag.putString("productivity_node", productivityNodeId.toString());
        }
        tag.putInt("productivity_level", productivityLevel);
        tag.putLong("productivity_unit_work", productivityUnitWork);
        if (!legacyChargeReturn.isEmpty()) { // §84: still waiting to be put back
            ListTag legacyTag = new ListTag();
            for (ItemStack stack : legacyChargeReturn) {
                legacyTag.add(stack.save(new CompoundTag()));
            }
            tag.put("legacy_charge_return", legacyTag);
        }
        // §74: science_cycle_ticks / last_processed_node / last_processed_level are no longer
        // written - the state they protected does not exist any more. An old tag is simply ignored
        // on load, which is the whole migration this block entity needs.
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        List<ResourceLocation> ids = new ArrayList<>();
        ListTag idsTag = tag.getList("conversion_order", Tag.TAG_STRING);
        for (int i = 0; i < idsTag.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(idsTag.getString(i));
            if (id != null) {
                ids.add(id);
            }
        }
        this.conversionOrder = ids;
        // §53: restore the per-slot accepted-item matchers alongside the id list, so isItemValid
        // is correct from the moment the block entity loads (before the first server tick's
        // rebuildInputSlots()).
        List<Either<ResourceLocation, TagKey<Item>>> filters = new ArrayList<>(ids.size());
        boolean[] allowed = new boolean[ids.size()];
        int maxPackTier = labTier().maxInputSciencePackTier();
        for (int i = 0; i < ids.size(); i++) {
            ResearchConversion conversion = ResearchDataManager.conversions().get(ids.get(i));
            filters.add(conversion == null ? Either.left(new ResourceLocation("minecraft", "air")) : conversion.input());
            // §83: an unknown conversion already matches nothing (the "air" filter above).
            allowed[i] = conversion == null || conversion.tier() <= maxPackTier;
        }
        this.inputSlotFilters = List.copyOf(filters);
        this.inputSlotAllowed = allowed;
        ItemStackHandler handler = createInputHandler(ids.size());
        if (tag.contains("input_slots")) {
            handler.deserializeNBT(tag.getCompound("input_slots"));
        }
        this.inputSlots = handler;
        // §81 [6]: load() swaps the handler too, so the memoized capability has to follow it here
        // just as it does in rebuildInputSlots().
        this.inputSlotsCap.invalidate();
        this.inputSlotsCap = LazyOptional.of(() -> inputSlots);
        // §81 [22] 実機検証で見つけた退行の修正 (2026-11-01): the constructor already ran
        // rebuildInputSlots() against the LIVE data and stamped lastConversionsRef with it; load()
        // then overwrites conversionOrder and inputSlots with whatever the save holds. That left the
        // short-circuit in rebuildInputSlots() looking at a self-consistent pair (slots == order
        // size) under an unchanged map reference, so a lab saved under an older
        // research_lab_tier (e.g. max_input_science_pack_tier 1, two slots) NEVER picked up a tier
        // or conversion change - it kept the stale layout for the life of the world. Before §81 [22]
        // the unconditional per-tick rebuild hid this. Clearing the stamp makes the next call
        // recompute exactly once, after which the per-tick short-circuit works as intended.
        this.lastConversionsRef = null;
        this.lastLabTiersRef = null; // §83
        // §81 [19] (2026-10-31): normalized to the slot count rather than adopted verbatim. A saved
        // array shorter than `conversion_order` (a pre-§53 save, or one written while fewer
        // conversions were loaded) made the very first `slotProgress[slot]++` in the legacy currency
        // path throw ArrayIndexOutOfBoundsException and take the whole chunk's tick with it.
        this.slotProgress = tag.contains("slot_progress")
                ? Arrays.copyOf(tag.getIntArray("slot_progress"), ids.size())
                : new int[ids.size()];
        this.productivityWork = tag.getLong("productivity_work"); // §75
        this.productivityNodeId = tag.contains("productivity_node") // §84
                ? ResourceLocation.tryParse(tag.getString("productivity_node"))
                : null;
        this.productivityLevel = tag.getInt("productivity_level");
        this.productivityUnitWork = tag.getLong("productivity_unit_work");
        // §84: migration. A pre-§84 save may hold a §75 prepaid charge: the packs taken out of the
        // slots and the work still left on them. Those packs go back into the slots, worn by the
        // share of the cycle that had already been spent, instead of silently vanishing.
        List<ItemStack> returning = new ArrayList<>();
        ListTag legacyTag = tag.getList("legacy_charge_return", Tag.TAG_COMPOUND);
        for (int i = 0; i < legacyTag.size(); i++) {
            ItemStack stack = ItemStack.of(legacyTag.getCompound(i));
            if (!stack.isEmpty()) {
                returning.add(stack);
            }
        }
        long oldWork = tag.getLong("charged_work");
        long oldUnit = tag.getLong("charged_unit_work");
        if (oldWork > 0 && oldUnit > 0) {
            int wear = (int) Math.max(0L, Math.min(PackWear.SCALE - 1L,
                    (oldUnit - Math.min(oldWork, oldUnit)) * PackWear.SCALE / oldUnit));
            ListTag chargedItemsTag = tag.getList("charged_items", Tag.TAG_COMPOUND);
            for (int i = 0; i < chargedItemsTag.size(); i++) {
                ItemStack stack = ItemStack.of(chargedItemsTag.getCompound(i));
                if (!stack.isEmpty()) {
                    PackWear.set(stack, wear);
                    returning.add(stack);
                }
            }
        }
        this.legacyChargeReturn = List.copyOf(returning);
        if (tag.contains("module_slots")) {
            moduleSlots.deserializeNBT(tag.getCompound("module_slots"));
        }
        if (tag.contains("energy")) {
            energyStorage.deserializeNBT(tag.get("energy"));
        }
        if (tag.contains("fuel_slot")) {
            fuelSlot.deserializeNBT(tag.getCompound("fuel_slot"));
        }
        fuelBurnTicksRemaining = tag.contains("fuel_burn_ticks") ? tag.getInt("fuel_burn_ticks") : 0;
        if (tag.contains("scope_key")) {
            this.scopeKey = tag.getUUID("scope_key");
        }
    }
}
