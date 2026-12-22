package com.yuhhamu.researchlib.core.compat.jade;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Remembers which recipe a machine was last refused because of research, so Jade can say why a modded
 * machine stands still. The lock gates feed it; it uses no Jade classes and records nothing without
 * Jade.
 *
 * <p>Many machines only search for a recipe when their contents change, so a refusal is kept as long
 * as the contents stay the same. A machine with no visible contents keeps it only for
 * {@link #BLIND_TICKS}.</p>
 */
public final class MachineLockRecorder {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int BLIND_TICKS = 100;
    private static final int REFRESH_TICKS = 10;
    private static final int RECIPES_PER_MACHINE = 4;

    private static final Map<BlockEntity, Map<ResourceLocation, Entry>> MACHINES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static Boolean jadeLoaded;

    /** A refusal that still applies. {@code scope} is {@code null} when the machine has no known owner. */
    record Stop(ResourceLocation recipeId, @Nullable UUID scope) {
    }

    /** {@code contents} is {@code null} when nothing is visible inside. */
    private record Entry(@Nullable UUID scope, @Nullable Integer contents, long time) {
    }

    /** Records a refusal judged by the machine placer's research. */
    public static void record(BlockEntity machine, ResourceLocation recipeId) {
        if (!wants(machine) || isFresh(machine, recipeId)) {
            return;
        }
        ServerLevel level = (ServerLevel) machine.getLevel();
        UUID scope = WhoPutItTherePlacerLookup.placerScopeOf(level, machine.getBlockPos())
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        put(machine, recipeId, scope);
    }

    /** Records a refusal judged by {@code scope}. */
    public static void record(BlockEntity machine, ResourceLocation recipeId, @Nullable UUID scope) {
        if (wants(machine) && !isFresh(machine, recipeId)) {
            put(machine, recipeId, scope);
        }
    }

    static List<Stop> stops(ServerLevel level, BlockEntity machine) {
        Map<ResourceLocation, Entry> entries = MACHINES.get(machine);
        if (entries == null) {
            return List.of();
        }
        Integer contents = contentsOf(machine);
        long now = level.getGameTime();
        List<Stop> stops = new ArrayList<>(entries.size());
        for (Iterator<Map.Entry<ResourceLocation, Entry>> it = entries.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<ResourceLocation, Entry> next = it.next();
            ResourceLocation recipeId = next.getKey();
            Entry entry = next.getValue();
            boolean same = entry.contents() == null
                    ? contents == null && now - entry.time() <= BLIND_TICKS
                    : entry.contents().equals(contents);
            if (!same || !ResearchRecipeIndex.isGated(recipeId)
                    || ResearchLockedRecipeSupport.isRecipeUnlocked(level.getServer().overworld(), entry.scope(), recipeId)) {
                it.remove();
                continue;
            }
            stops.add(new Stop(recipeId, entry.scope()));
        }
        return stops;
    }

    private static boolean wants(BlockEntity machine) {
        if (jadeLoaded == null) {
            jadeLoaded = ModList.get().isLoaded("jade");
        }
        Level level = machine.getLevel();
        return jadeLoaded && level instanceof ServerLevel serverLevel && serverLevel.getServer().isSameThread();
    }

    /** Stalled machines ask every tick; reading their contents that often is not needed. */
    private static boolean isFresh(BlockEntity machine, ResourceLocation recipeId) {
        Map<ResourceLocation, Entry> entries = MACHINES.get(machine);
        Entry entry = entries == null ? null : entries.get(recipeId);
        return entry != null && machine.getLevel().getGameTime() - entry.time() < REFRESH_TICKS;
    }

    private static void put(BlockEntity machine, ResourceLocation recipeId, @Nullable UUID scope) {
        Map<ResourceLocation, Entry> entries = MACHINES.computeIfAbsent(machine, key -> new LinkedHashMap<>());
        if (!entries.containsKey(recipeId)) {
            LOGGER.debug("research_lib: machine at {} refused locked recipe {}", machine.getBlockPos(), recipeId);
            if (entries.size() >= RECIPES_PER_MACHINE) {
                entries.remove(entries.keySet().iterator().next());
            }
        }
        entries.put(recipeId, new Entry(scope, contentsOf(machine), machine.getLevel().getGameTime()));
    }

    /**
     * A hash of the items and fluids inside. A machine with none of its own (a Create mixer or press)
     * is judged by the two blocks below it.
     */
    @Nullable
    private static Integer contentsOf(BlockEntity machine) {
        try {
            int hash = hash(machine);
            if (hash == 0) {
                Level level = machine.getLevel();
                for (int down = 1; down <= 2; down++) {
                    BlockEntity below = level.getBlockEntity(machine.getBlockPos().below(down));
                    if (below != null) {
                        hash = 31 * hash + hash(below);
                    }
                }
            }
            return hash == 0 ? null : hash;
        } catch (RuntimeException e) {
            LOGGER.debug("research_lib: could not read the contents of the machine at {}", machine.getBlockPos(), e);
            return null;
        }
    }

    private static int hash(BlockEntity blockEntity) {
        int hash = 0;
        IItemHandler items = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        if (items != null) {
            for (int slot = 0; slot < items.getSlots(); slot++) {
                hash = add(hash, slot, items.getStackInSlot(slot));
            }
        } else if (blockEntity instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                hash = add(hash, slot, container.getItem(slot));
            }
        }
        IFluidHandler fluids = blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER).orElse(null);
        if (fluids != null) {
            for (int tank = 0; tank < fluids.getTanks(); tank++) {
                FluidStack fluid = fluids.getFluidInTank(tank);
                if (!fluid.isEmpty()) {
                    hash = 31 * hash + 31 * fluid.getFluid().hashCode() + fluid.getAmount();
                }
            }
        }
        return hash;
    }

    private static int add(int hash, int slot, ItemStack stack) {
        return stack.isEmpty() ? hash : 31 * hash + 961 * slot + 31 * stack.getItem().hashCode() + stack.getCount();
    }

    private MachineLockRecorder() {
    }
}
