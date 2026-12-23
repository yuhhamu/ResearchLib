package com.yuhhamu.researchlib.core.compat.tconstruct;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Install locks per material, {@code <namespace>:material/<path>}, checked on what a table is about to hand
 * out: {@code Material} on a part, {@code tic_materials} on a tool. Variants ({@code #oak}) share the id.
 */
public final class TinkersMaterials {

    /** True when some material of {@code result} has a lock at all, locked or not. */
    public static boolean anyGated(ItemStack result) {
        if (result.isEmpty() || !ResearchLibServerConfig.enableElementLock()) {
            return false;
        }
        for (ResourceLocation id : materials(result)) {
            if (ResearchElementIndex.isItemGated(ItemLockKind.INSTALL, id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when {@code result} holds a locked material that the tool going in did not already have, so
     * adding modifiers to or repairing an existing tool stays possible.
     *
     * @param input the stack being worked on; only a finished tool counts, a part being turned into one does not
     * @param user  the player looking at the table, or {@code null} for the acting player or the placer
     */
    public static boolean isLocked(ItemStack result, ItemStack input, @Nullable Player user, BlockEntity table) {
        if (!anyGated(result)) {
            return false;
        }
        Set<ResourceLocation> added = materials(result);
        if (input.getTag() != null && input.getTag().contains("tic_materials")) {
            added.removeAll(materials(input));
        }
        for (ResourceLocation id : added) {
            if (user instanceof ServerPlayer ? InstallLock.isLockedFor(user, id) : InstallLock.isLocked(id, table)) {
                InstallLock.notify(user instanceof ServerPlayer ? user : GenericCraftGate.actingPlayer());
                return true;
            }
        }
        return false;
    }

    private static Set<ResourceLocation> materials(ItemStack stack) {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return ids;
        }
        add(ids, tag.getString("Material"));
        ListTag list = tag.getList("tic_materials", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            add(ids, list.getString(i));
        }
        return ids;
    }

    private static void add(Set<ResourceLocation> ids, String variant) {
        int hash = variant.indexOf('#');
        ResourceLocation material = variant.isEmpty() ? null
                : ResourceLocation.tryParse(hash < 0 ? variant : variant.substring(0, hash));
        if (material != null) {
            ids.add(VariantIds.of("material", material));
        }
    }

    private TinkersMaterials() {
    }
}
