package com.yuuhamu.researchlib.core.compat.vanilla;

import com.yuuhamu.researchlib.core.compat.TrackedMachineBlocks;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;

/**
 * Which vanilla work-station blocks get placer-scope tracking (design doc §12.5): the furnace
 * family ({@link AbstractFurnaceBlock} covers furnace/blast furnace/smoker — verified 2026-08-14
 * against the real decompiled 1.20.1 source and the exact pinned Forge 47.4.6 jar that none of the
 * three overrides the base class's cooking gate) and {@link CampfireBlock} (covers both regular and
 * soul campfire, which share the same block class — verified via the same source pass,
 * {@code CampfireBlock}'s single constructor takes an {@code isSoul}-style boolean rather than being
 * subclassed per variant).
 *
 * <p>Moved into {@code core.compat.vanilla} 2026-08-14 (design doc §12.7) as part of generalizing
 * the placer-scope tracking machinery for future mod compats. This class now registers its own
 * predicate into {@link TrackedMachineBlocks} via {@link #bootstrap()} instead of
 * {@code core.compat.MachinePlacementHandler} hardcoding a reference to it.</p>
 */
public final class VanillaStationBlocks {

    /** Called once from {@code ResearchLib()}'s constructor, alongside the other module bootstraps. */
    public static void bootstrap() {
        TrackedMachineBlocks.register(VanillaStationBlocks::isTracked);
    }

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
