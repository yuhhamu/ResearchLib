package com.yuhhamu.researchlib.core.lock;

import net.minecraft.resources.ResourceLocation;

/**
 * Virtual ids for things that share one item or block id: {@code <namespace>:<category>/<path>},
 * e.g. {@code irons_spellbooks:spell/fireball} or {@code tconstruct:material/iron}. A tier or level
 * is one more path segment: {@code mekanism:module_radiation_shielding_unit/2}.
 */
public final class VariantIds {

    public static ResourceLocation of(String category, ResourceLocation variant) {
        return new ResourceLocation(variant.getNamespace(), category + "/" + variant.getPath());
    }

    public static ResourceLocation tier(ResourceLocation id, Object tier) {
        return new ResourceLocation(id.getNamespace(), id.getPath() + "/" + tier);
    }

    private VariantIds() {
    }
}
