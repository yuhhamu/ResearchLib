package com.yuuhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Built-in lock target {@code research_lib:element} (design doc §14.3) - "existence-level" locking
 * of items/blocks, independent of any specific recipe. Declares that this node manages whether the
 * listed items can be picked up from the world / used (right-click), and whether the listed blocks
 * can be placed. Unlike {@link RecipeLockTarget} this only blocks the three broad interactions
 * §14.3 specifies (pickup/place/use) - it does not attempt to block every conceivable way to
 * "obtain" an item (crafting results, container withdrawal, etc. are explicitly out of scope, same
 * narrow-by-design choice as {@code core.trigger.PickupItemTrigger}).
 *
 * <p>{@code hide_from_jei} (§14.3, confirmed 2026-08-14 "JEI表示は既定値表示、非表示もできる") defaults to
 * {@code false} (JEI stays fully browsable by default, matching §12.1/§12.2's existing policy for
 * recipes). When {@code true}, an item/block declared here is unconditionally removed from JEI's
 * ingredient list by {@code client.jei.ResearchLibJeiPlugin} - this is a static, not per-player,
 * decision (consistent with how that same class already treats recipe gating via {@code isGated} -
 * see its Javadoc), intended for permanent spoiler-prevention rather than a live reveal-on-unlock
 * effect.</p>
 */
public record ElementLockTarget(List<ResourceLocation> items, List<ResourceLocation> blocks, boolean hideFromJei) implements LockTarget {

    public static final Codec<ElementLockTarget> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(ElementLockTarget::items),
            ResourceLocation.CODEC.listOf().optionalFieldOf("blocks", List.of()).forGetter(ElementLockTarget::blocks),
            Codec.BOOL.optionalFieldOf("hide_from_jei", false).forGetter(ElementLockTarget::hideFromJei)
    ).apply(instance, ElementLockTarget::new));

    public static final LockTargetType<ElementLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "element"), CODEC);

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
