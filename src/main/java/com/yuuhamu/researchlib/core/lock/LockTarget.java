package com.yuuhamu.researchlib.core.lock;

/**
 * A single "thing this node manages the lock state of" declaration (design doc §14.2). Unlike
 * {@link com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffect}, a {@code LockTarget} has no
 * {@code apply()} of its own to run - it is purely declarative data, consulted by whatever
 * subsystem owns that kind of lock (recipe crafting, item/block existence, non-craft actions) to
 * answer "is this currently locked for scope X". Implementations are data-driven via
 * {@link LockTargetType}, using the same "type id -&gt; Codec" dispatch-registry pattern as
 * {@code ResearchUnlockEffect}/{@code ResearchTriggerCondition} (§6.2/§6.10).
 */
public interface LockTarget {

    LockTargetType<?> type();
}
