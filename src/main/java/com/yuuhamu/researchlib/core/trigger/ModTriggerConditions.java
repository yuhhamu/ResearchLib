package com.yuuhamu.researchlib.core.trigger;

import java.util.Objects;

/**
 * Force-initializes the built-in trigger condition types under the {@code research_lib} namespace
 * (design doc §6.10), mirroring {@code core.module.ModModuleEffects.bootstrap()}.
 *
 * <p>{@link CraftItemTrigger}/{@link PickupItemTrigger} register themselves via their own
 * {@code TYPE} static field initializer, following the same pattern already used by
 * {@code UnlockRecipeEffect}/{@code FireEventEffect} (§12.2). Because Java class initialization is
 * lazy, that {@code TYPE} field is only guaranteed to run once something actively references the
 * class (JLS 12.4.1) — referencing it here, from an explicit {@code bootstrap()} that
 * {@code ResearchLib}'s constructor calls eagerly (mirroring the proven-safe
 * {@code ModModuleEffects.bootstrap()} call site), removes any doubt about ordering relative to
 * the first {@code research_node} datapack reload.</p>
 */
public final class ModTriggerConditions {

    public static void bootstrap() {
        Objects.requireNonNull(CraftItemTrigger.TYPE);
        Objects.requireNonNull(PickupItemTrigger.TYPE);
    }

    private ModTriggerConditions() {
    }
}
