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
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The research bench block entity (design doc §6.12). Holds exactly one {@link ItemStackHandler}
 * slot restricted to whichever single item/tag the bench's {@code research_bench} ->
 * {@code research_conversion} chain accepts, plus the placer's scope key (same pattern as
 * {@link ResearchLabBlockEntity}). Processing itself happens in {@link #crank(ServerLevel)},
 * invoked once per "crank click" from the GUI (see {@code CrankBenchPacket}) rather than from a
 * {@code BlockEntityTicker} - the bench never advances on its own.
 */
public class ResearchBenchBlockEntity extends BlockEntity implements MenuProvider {

    private final ResourceLocation benchId;
    private UUID scopeKey;
    private final ItemStackHandler slot;
    private final LazyOptional<IItemHandler> slotCap;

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

    /** The single {@link ResearchConversion} this bench accepts (§6.12's "one science pack only" restriction), if loaded. */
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

    /**
     * One "crank turn" (§6.12's confirmed 即時処理方式): if the slot holds a valid item and the
     * scope's currently selected node (§6.4) actually needs the accepted conversion's currency,
     * consumes exactly one item from the slot and credits {@code amount} of that currency straight
     * to the selected node's own progress via the same {@link ResearchProgressStore} entry point
     * the electric lab's tick loop uses (§6.3/§6.9) - so unlock/queue-advance/event-firing logic is
     * never duplicated. Returns {@code true} iff a crank turn actually happened (used by the packet
     * handler to decide whether a re-sync is needed).
     */
    public boolean crank(ServerLevel overworld) {
        if (scopeKey == null) {
            return false;
        }
        ResearchConversion conversion = acceptedConversion();
        if (conversion == null) {
            return false;
        }
        ItemStack stack = slot.getStackInSlot(0);
        if (!matchesConversion(stack, conversion)) {
            return false;
        }
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        Optional<ResourceLocation> selectedOpt = progress.selectedNode();
        if (selectedOpt.isEmpty()) {
            return false; // §6.3/§6.12: idle without a selected node, same as the electric lab
        }
        ResearchNode node = ResearchDataManager.nodes().get(selectedOpt.get());
        if (node == null) {
            return false;
        }
        Set<ResourceLocation> neededCurrencies = node.cost().stream()
                .map(ResearchNode.CostEntry::currency)
                .collect(java.util.stream.Collectors.toSet());
        if (!neededCurrencies.contains(conversion.currency())) {
            return false; // §6.3: the selected node has no use for this currency right now
        }

        slot.extractItem(0, 1, false);
        ResearchProgressStore.addCurrencyAndCheckUnlock(overworld, scopeKey, conversion.currency(), conversion.amount());
        NetworkHandler.syncToScope(overworld, scopeKey);
        setChanged();
        return true;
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
    }
}
