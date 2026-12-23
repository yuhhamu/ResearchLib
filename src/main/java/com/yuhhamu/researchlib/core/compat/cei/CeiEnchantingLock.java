package com.yuhhamu.researchlib.core.compat.cei;

import com.yuhhamu.researchlib.core.lock.ModActionLock;
import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;

/**
 * The built-in enchanting action locks for Create: Enchantment Industry's blaze machines, judged by the
 * placer's research. Books and templates map to no action, as at the enchanting table and anvil.
 */
public final class CeiEnchantingLock {

    /** A blaze enchanter about to enchant {@code stack}. */
    public static boolean blocksEnchanting(@Nullable BlockEntity machine, ItemStack stack) {
        return locked(machine, VanillaActionLocks.enchantingAction(stack));
    }

    /** A blaze forger in {@code MERGE}, {@code APPLY} or {@code EXTRACT} mode about to work on two stacks. */
    public static boolean blocksForging(BlockEntity machine, String mode, ItemStack first, ItemStack second) {
        if (mode.equals("EXTRACT")) {
            return locked(machine, VanillaActionLocks.GRINDSTONE);
        }
        ResourceLocation firstAction = VanillaActionLocks.enchantingAction(first);
        ResourceLocation secondAction = VanillaActionLocks.enchantingAction(second);
        // Two pieces of gear merged is what the anvil gates as repair.
        if (mode.equals("MERGE") && firstAction != null && secondAction != null) {
            return locked(machine, VanillaActionLocks.ANVIL_REPAIR);
        }
        return locked(machine, firstAction != null ? firstAction : secondAction);
    }

    private static boolean locked(@Nullable BlockEntity machine, @Nullable ResourceLocation action) {
        return action != null && ModActionLock.isLockedFor(machine, action);
    }

    private CeiEnchantingLock() {
    }
}
