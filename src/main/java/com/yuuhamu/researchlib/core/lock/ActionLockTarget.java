package com.yuuhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

/**
 * Built-in lock target {@code research_lib:action} (design doc §14.4/§14.8) - non-craft action
 * locking. Unlike {@link RecipeLockTarget}/{@link ElementLockTarget}, a single instance locks
 * exactly one action id (a node declaring multiple actions simply lists multiple
 * {@code research_lib:action} entries in its {@code locks} array - matches the JSON example in
 * §14.2/§14.4).
 *
 * <p>The {@code action} id is not itself backed by a Codec-dispatch registry the way
 * {@link LockTargetType} is - it is a plain {@link ResourceLocation} tag consulted two different
 * ways (§14.8's hybrid Tier1/Tier2 split):</p>
 * <ul>
 *   <li><b>Tier1 (native)</b>: {@code core.lock.ActionLockEventHandler} hardcodes recognition of
 *       the five {@code research_lib:}-namespaced action ids listed in §14.4 and cancels their
 *       corresponding Forge events natively - no KubeJS required.</li>
 *   <li><b>Tier2 (KubeJS)</b>: any other action id (a modpack's own invented id, or a
 *       {@code research_lib:} id used from a modpack-authored event ResearchLib doesn't natively
 *       hook) is only ever consulted via the {@code ResearchLib.isActionLocked(player, actionId)}
 *       KubeJS binding ({@code core.compat.kubejs.ResearchLibJS#isActionLocked}) - the modpack's own
 *       {@code startup_scripts} decide which Forge event to cancel.</li>
 * </ul>
 */
public record ActionLockTarget(ResourceLocation action) implements LockTarget {

    public static final Codec<ActionLockTarget> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("action").forGetter(ActionLockTarget::action)
    ).apply(instance, ActionLockTarget::new));

    public static final LockTargetType<ActionLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "action"), CODEC);

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
