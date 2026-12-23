package com.yuhhamu.researchlib.core.compat.mekanism;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleHelper;
import mekanism.common.content.gear.IModuleItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Stacked modules: install lock {@code <module item id>/<n>} forbids the n-th and later copies of that module
 * in one piece of gear. The first copy is the plain item lock.
 */
public final class MekanismModuleStages {

    /** How many copies of this module may be installed, at most {@code max}. */
    public static int cap(ItemStack module, @Nullable BlockEntity station, int max) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(module.getItem());
        if (id != null) {
            for (int stage = 2; stage <= max; stage++) {
                if (InstallLock.isLocked(VariantIds.tier(id, stage), station)) {
                    return stage - 1;
                }
            }
        }
        return max;
    }

    /** True when putting this module into this gear would be a locked second or later copy. */
    public static boolean nextStageLocked(ItemStack module, ItemStack gear, @Nullable BlockEntity station) {
        if (gear.isEmpty() || !(module.getItem() instanceof IModuleItem item)) {
            return false;
        }
        IModule<?> installed = IModuleHelper.INSTANCE.load(gear, item.getModuleData());
        if (installed == null) {
            return false;
        }
        int next = installed.getInstalledCount() + 1;
        return next <= item.getModuleData().getMaxStackSize() && cap(module, station, next) < next;
    }

    private MekanismModuleStages() {
    }
}
