package com.yuuhamu.researchlib.core.station;

import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;

/**
 * Which vanilla work-station blocks {@link VanillaStationPlacementHandler} tracks placer-scope for
 * (design doc §12.5): the furnace family ({@link AbstractFurnaceBlock} covers furnace/blast
 * furnace/smoker — verified 2026-08-14 against the real decompiled 1.20.1 source and the exact
 * pinned Forge 47.4.6 jar that none of the three overrides the base class's cooking gate) and
 * {@link CampfireBlock} (covers both regular and soul campfire, which share the same block class —
 * verified via the same source pass, {@code CampfireBlock}'s single constructor takes an
 * {@code isSoul}-style boolean rather than being subclassed per variant).
 */
public final class VanillaStationBlocks {

    public static boolean isFurnaceFamily(Block block) {
        return block instanceof AbstractFurnaceBlock;
    }

    public static boolean isCampfire(Block block) {
        return block instanceof CampfireBlock;
    }

    public static boolean isTracked(Block block) {
        return isFurnaceFamily(block) || isCampfire(block);
    }

    private VanillaStationBlocks() {
    }
}
