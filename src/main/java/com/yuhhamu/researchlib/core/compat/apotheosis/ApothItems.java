package com.yuhhamu.researchlib.core.compat.apotheosis;

import com.yuhhamu.researchlib.core.lock.VariantIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Virtual ids of Apotheosis stacks, read from the NBT so that nothing here needs Apotheosis:
 * {@code apotheosis:gem/<path>} for a gem and {@code apotheosis:rarity/<path>} for affixed gear.
 */
public final class ApothItems {

    @Nullable
    public static ResourceLocation gemId(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        ResourceLocation gem = tag == null ? null : ResourceLocation.tryParse(tag.getString("gem"));
        return gem == null || gem.getPath().isEmpty() ? null : VariantIds.of("gem", gem);
    }

    /** {@code null} for anything without affixes: gems and plain socketed gear carry no {@code affixes}. */
    @Nullable
    public static ResourceLocation affixRarityId(ItemStack stack) {
        CompoundTag data = stack.getTagElement("affix_data");
        if (data == null || data.getCompound("affixes").isEmpty()) {
            return null;
        }
        String raw = data.getString("rarity");
        // Older stacks store the bare name, which Apotheosis reads as its own namespace.
        ResourceLocation rarity = raw.isEmpty() ? null
                : ResourceLocation.tryParse(raw.indexOf(':') < 0 ? "apotheosis:" + raw : raw);
        return rarity == null ? null : VariantIds.of("rarity", rarity);
    }

    private ApothItems() {
    }
}
