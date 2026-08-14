package com.yuuhamu.researchlib.core.compat;

import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Pluggable registry of "which blocks does {@link MachinePlacementHandler} need to track placer
 * scope for" (design doc §12.7, generalized 2026-08-14). Each compat module (vanilla built-in
 * furnace-family/campfire, and future per-mod compats such as Mekanism, §12.8 planning) registers
 * its own {@link Predicate} here at bootstrap, rather than {@link MachinePlacementHandler} having to
 * hardcode every mod it might ever cover.
 *
 * <p>This is intentionally a plain predicate registry rather than a heavier plugin-discovery system
 * (ServiceLoader, annotation scanning, etc.): every existing "which types does this registry know
 * about" mechanism in ResearchLib (see {@code ResearchUnlockEffects}, {@code
 * ResearchTriggerConditions}, {@code ResearchModuleEffects}) already follows the same shape —
 * an explicit {@code bootstrap()} static method per module, called once from {@code ResearchLib()}'s
 * constructor. Adding a new mod compat module here means: (1) register its tracked-block predicate
 * in its own {@code bootstrap()}, (2) call that {@code bootstrap()} from the constructor, (3) gate
 * its own config toggle and craft-gate logic in its own package, mirroring
 * {@code core.compat.vanilla}.</p>
 */
public final class TrackedMachineBlocks {

    private static final List<Predicate<Block>> PREDICATES = new CopyOnWriteArrayList<>();

    public static void register(Predicate<Block> predicate) {
        PREDICATES.add(predicate);
    }

    public static boolean isTracked(Block block) {
        for (Predicate<Block> predicate : PREDICATES) {
            if (predicate.test(block)) {
                return true;
            }
        }
        return false;
    }

    private TrackedMachineBlocks() {
    }
}
