package com.yuhhamu.researchlib.core.compat.industrialforegoing;

import com.buuz135.industrial.item.infinity.InfinityTier;
import com.buuz135.industrial.item.infinity.ItemInfinity;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.Locale;

/**
 * Infinity tool tiers follow from the stored energy, so a locked tier ({@code <item id>/<tier>}) only caps what
 * the tool is read as. The cap of whoever carries the tool is written on the stack, because the tier is read by
 * static methods that know no player, on both sides. The energy itself is never changed.
 */
public final class InfinityTierCap {

    private static final String TAG = "ResearchLibTierCap";
    private static final int CHECK_INTERVAL_TICKS = 5;

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(InfinityTierCap::onPlayerTick);
    }

    /** The stored energy as far as tiers are concerned. */
    public static long power(ItemStack stack, long stored) {
        int cap = capOf(stack);
        return cap > 0 ? Math.min(stored, InfinityTier.values()[cap].getPowerNeeded() - 1) : stored;
    }

    public static InfinityTier tier(ItemStack stack, InfinityTier selected) {
        int cap = capOf(stack);
        return cap > 0 && selected.ordinal() >= cap ? InfinityTier.values()[cap - 1] : selected;
    }

    public static boolean isCapped(ItemStack stack) {
        return capOf(stack) > 0;
    }

    /** Ordinal of the lowest locked tier, 0 for none. */
    private static int capOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        int cap = tag == null ? 0 : tag.getInt(TAG);
        return cap > 0 && cap < InfinityTier.values().length ? cap : 0;
    }

    private static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            update(player, player.getInventory().getItem(slot));
        }
        update(player, player.containerMenu.getCarried());
        if (ModList.get().isLoaded("curios")) {
            updateCurios(player);
        }
    }

    private static void updateCurios(ServerPlayer player) {
        CuriosApi.getCuriosInventory(player).ifPresent(curios -> {
            for (int slot = 0; slot < curios.getEquippedCurios().getSlots(); slot++) {
                update(player, curios.getEquippedCurios().getStackInSlot(slot));
            }
        });
    }

    private static void update(ServerPlayer player, ItemStack stack) {
        if (!(stack.getItem() instanceof ItemInfinity)) {
            return;
        }
        int cap = lockedFrom(player, stack);
        if (cap == capOf(stack)) {
            return;
        }
        if (cap > 0) {
            stack.getOrCreateTag().putInt(TAG, cap);
        } else {
            stack.removeTagKey(TAG);
        }
    }

    private static int lockedFrom(ServerPlayer player, ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        InfinityTier[] tiers = InfinityTier.values();
        for (int i = 1; id != null && i < tiers.length; i++) {
            if (InstallLock.isLockedFor(player, VariantIds.tier(id, tiers[i].name().toLowerCase(Locale.ROOT)))) {
                return i;
            }
        }
        return 0;
    }

    private InfinityTierCap() {
    }
}
