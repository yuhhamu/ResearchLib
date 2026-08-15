package com.yuuhamu.researchlib.block;

import com.yuuhamu.researchlib.core.data.ResearchConversion;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchLabTier;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.module.ModifierKey;
import com.yuuhamu.researchlib.core.module.ResearchModuleEffect;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import com.yuuhamu.researchlib.item.ResearchModuleItem;
import com.yuuhamu.researchlib.network.NetworkHandler;
import com.yuuhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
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
    private ItemStackHandler inputSlots = new ItemStackHandler(0);
    private int[] slotProgress = new int[0];
    private final ItemStackHandler moduleSlots;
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
    private int clientEnergyStored = 0;
    private int clientEnergyCapacity = 0;
    private final ContainerData energyData = new ContainerData() {
        @Override
        public int get(int index) {
            if (index == 0) {
                return (int) Math.min(energyStorage.getEnergyStored(), Short.MAX_VALUE);
            }
            if (index == 1) {
                return (int) Math.min(energyStorage.getMaxEnergyStored(), Short.MAX_VALUE);
            }
            return fuelBurnTicksRemaining;
        }
        @Override
        public void set(int index, int value) {
            if (index == 0) {
                clientEnergyStored = value;
            } else if (index == 1) {
                clientEnergyCapacity = value;
            } else {
                fuelBurnTicksRemaining = value;
            }
        }
        @Override
        public int getCount() {
            return 3;
        }
    };

    private final LazyOptional<IItemHandler> inputSlotsCap = LazyOptional.of(() -> inputSlots);
    // Not initialized inline: it captures energyStorage, which is only assigned in the constructor
    // body (its capacity depends on the tier data resolved from labTierId), so field-initializer
    // order would make it observe an unassigned blank final. Assigned at the end of the constructor
    // instead (see below).
    private final LazyOptional<net.minecraftforge.energy.IEnergyStorage> energyCap;

    public ResearchLabBlockEntity(BlockPos pos, BlockState state, ResourceLocation labTierId) {
        super(ModBlockEntities.RESEARCH_LAB.get(), pos, state);
        this.labTierId = labTierId;
        ResearchLabTier tier = labTier();
        this.moduleSlots = new ItemStackHandler(tier.moduleSlots()) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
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
        ResearchLabTier tier = labTier();
        List<ResourceLocation> ids = ResearchDataManager.conversions().entrySet().stream()
                .filter(e -> e.getValue().tier() <= tier.maxInputSciencePackTier())
                .map(Map.Entry::getKey)
                .sorted()
                .collect(Collectors.toList());
        if (ids.equals(conversionOrder) && inputSlots.getSlots() == ids.size()) {
            return;
        }
        ItemStackHandler newHandler = new ItemStackHandler(ids.size()) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        int copyCount = Math.min(inputSlots.getSlots(), newHandler.getSlots());
        for (int i = 0; i < copyCount; i++) {
            newHandler.setStackInSlot(i, inputSlots.getStackInSlot(i));
        }
        this.inputSlots = newHandler;
        this.conversionOrder = ids;
        this.slotProgress = new int[ids.size()];
        setChanged();
    }

    public void setScopeKey(UUID scopeKey) {
        this.scopeKey = scopeKey;
        setChanged();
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

    public int fuelBurnTicksRemaining() {
        return fuelBurnTicksRemaining;
    }

    public int fuelBurnTicksTotal() {
        return labTier().redstoneBurnTicks();
    }

    public int clientEnergyStored() {
        return clientEnergyStored;
    }

    public int clientEnergyCapacity() {
        return clientEnergyCapacity;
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
            be.tickServer((ServerLevel) level);
        }
    }

    private void tickServer(ServerLevel level) {
        tickPowerGeneration();
        if (scopeKey == null) {
            return;
        }
        rebuildInputSlots();
        ServerLevel overworld = level.getServer().overworld();
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> selectedOpt = progress.selectedNode();
        if (selectedOpt.isEmpty()) {
            return; // ﾂｧ6.3: idle without a selected node, no power drawn
        }
        ResearchNode node = ResearchDataManager.nodes().get(selectedOpt.get());
        if (node == null) {
            return;
        }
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

    private boolean isRelevantSlot(int slot, Set<ResourceLocation> neededCurrencies) {
        ItemStack stack = inputSlots.getStackInSlot(slot);
        if (stack.isEmpty()) {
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
        ItemStackHandler handler = new ItemStackHandler(ids.size()) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        if (tag.contains("input_slots")) {
            handler.deserializeNBT(tag.getCompound("input_slots"));
        }
        this.inputSlots = handler;
        this.slotProgress = tag.contains("slot_progress") ? tag.getIntArray("slot_progress") : new int[ids.size()];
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
