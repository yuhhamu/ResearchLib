package com.yuhhamu.researchlib.core.unlock;

import java.util.Objects;

/**
 * Force-initializes the built-in {@code research_lib:} unlock effect types, mirroring {@code
 * core.lock.ModLockTargets}/{@code core.trigger.ModTriggerConditions}. Added 2026-08-15 alongside
 * the removal of {@code UnlockRecipeEffect} (§14.6 migration to {@code locks}/{@code reveals} +
 * {@code research_lib:recipe}): {@code FireEventEffect.TYPE}'s registration previously had no
 * explicit force-load call anywhere in this codebase (unlike every other type registry, which all
 * follow the explicit-bootstrap pattern per §6.10's JLS 12.4.1 reasoning) - it happened to work in
 * every prior boot verification, but through a class-loading trigger this class does not rely on
 * or need to identify. This makes the load explicit rather than incidental, matching every other
 * registry in the project.
 */
public final class ModUnlockEffects {

    public static void bootstrap() {
        Objects.requireNonNull(FireEventEffect.TYPE);
        Objects.requireNonNull(AttributeBonusEffect.TYPE); // §71 (F-7): level-scaled player attribute bonus
        Objects.requireNonNull(ClaimBonusEffect.TYPE);
    }

    private ModUnlockEffects() {
    }
}
