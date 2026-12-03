package com.yuhhamu.researchlib.core.trigger;

import java.util.Objects;

/**
 * Force-initializes the built-in trigger condition types under the {@code research_lib} namespace
 * (design doc §6.10, extended by §70/F-6), mirroring {@code core.module.ModModuleEffects.bootstrap()}.
 *
 * <p>Each trigger registers itself from its own {@code TYPE} static field initializer, following
 * the same pattern already used by {@code UnlockRecipeEffect}/{@code FireEventEffect} (§12.2).
 * Because Java class initialization is lazy, that {@code TYPE} field is only guaranteed to run once
 * something actively references the class (JLS 12.4.1) — referencing every one of them here, from
 * an explicit {@code bootstrap()} that {@code ResearchLib}'s constructor calls eagerly (mirroring
 * the proven-safe {@code ModModuleEffects.bootstrap()} call site), removes any doubt about ordering
 * relative to the first {@code research_node} datapack reload. <b>Every new built-in trigger type
 * must be added here</b>, or its {@code type} id simply fails to resolve at datapack load with
 * "Unknown research_lib trigger condition type".</p>
 */
public final class ModTriggerConditions {

    public static void bootstrap() {
        Objects.requireNonNull(CraftItemTrigger.TYPE);
        Objects.requireNonNull(PickupItemTrigger.TYPE);
        // §70 (F-6, 2026-09-10)
        Objects.requireNonNull(SmeltItemTrigger.TYPE);
        Objects.requireNonNull(MineBlockTrigger.TYPE);
        Objects.requireNonNull(PlaceBlockTrigger.TYPE);
        Objects.requireNonNull(KillEntityTrigger.TYPE);
        Objects.requireNonNull(EnterDimensionTrigger.TYPE);
    }

    private ModTriggerConditions() {
    }
}
