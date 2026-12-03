package com.yuhhamu.researchlib.core.compat.vanilla;

import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;

/**
 * Which vanilla work-station blocks get placer-scope tracking (design doc §12.5): the furnace
 * family ({@link AbstractFurnaceBlock} covers furnace/blast furnace/smoker - verified 2026-08-14
 * against the real decompiled 1.20.1 source and the exact pinned Forge 47.4.6 jar that none of the
 * three overrides the base class's cooking gate) and {@link CampfireBlock} (covers both regular and
 * soul campfire, which share the same block class - verified via the same source pass,
 * {@code CampfireBlock}'s single constructor takes an {@code isSoul}-style boolean rather than being
 * subclassed per variant).
 *
 * <p><b>§66 (2026-09-08)</b>: this class no longer registers a tracking predicate. Placement
 * recording moved wholesale to WhoPutItThere, which decides what to record purely from the
 * {@code #whoputitthere:tracked} block tag, so ResearchLib's {@code TrackedMachineBlocks} predicate
 * registry (§12.7) was deleted along with the rest of the old tracking machinery. The tag
 * membership equivalent to the predicate this class used to register now lives in
 * {@code data/whoputitthere/tags/blocks/tracked.json}: {@code minecraft:furnace},
 * {@code minecraft:blast_furnace}, {@code minecraft:smoker}, {@code minecraft:campfire},
 * {@code minecraft:soul_campfire}. Keep the two predicates below and that tag file in sync - the
 * predicates are still what {@link VanillaStationCraftGate} uses to decide <i>which config toggle</i>
 * applies to a given block entity, which the tag cannot express.</p>
 */
public final class VanillaStationBlocks {

    public static boolean isFurnaceFamily(Block block) {
        return block instanceof AbstractFurnaceBlock;
    }

    public static boolean isCampfire(Block block) {
        return block instanceof CampfireBlock;
    }

    private VanillaStationBlocks() {
    }
}
