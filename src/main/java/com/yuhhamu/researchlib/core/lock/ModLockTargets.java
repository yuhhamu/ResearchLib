package com.yuhhamu.researchlib.core.lock;

import java.util.Objects;

/**
 * Force-initializes the built-in {@code research_lib:} lock target types (design doc §14.2),
 * mirroring {@code core.trigger.ModTriggerConditions}/{@code core.module.ModModuleEffects}. Called
 * eagerly from {@code ResearchLib}'s constructor so the {@code TYPE} static field's registration
 * side effect is guaranteed to have run before the first {@code research_node} datapack reload,
 * regardless of whichever indirect class-loading trigger the rest of this codebase's registries
 * have historically (and unverifiedly) relied on.
 */
public final class ModLockTargets {

    public static void bootstrap() {
        Objects.requireNonNull(RecipeLockTarget.TYPE);
        Objects.requireNonNull(ElementLockTarget.TYPE);
        Objects.requireNonNull(ActionLockTarget.TYPE);
        Objects.requireNonNull(BrewingLockTarget.TYPE); // §24.2.1
        Objects.requireNonNull(RecipeTypeLockTarget.TYPE); // §89
    }

    private ModLockTargets() {
    }
}
