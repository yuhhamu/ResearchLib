package com.yuhhamu.researchlib.core.trigger;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * §70 (F-6, 2026-09-10): the "what just happened" payload handed to
 * {@link ResearchTriggerCondition#matches(TriggerContext)}.
 *
 * <p>Before F-6 the trigger interface took a bare {@code ItemStack}, which was enough while the
 * only two trigger kinds were craft/pickup but cannot express "mined this block" or "entered this
 * dimension". Rather than widening the signature per kind (or having
 * {@code TriggerUnlockHandler} filter by trigger class, as it used to), every server-side event
 * handler now builds one of these and asks every loaded trigger whether it matches: a trigger for
 * a different kind of event simply pattern-matches to {@code false}, so a new trigger kind is one
 * new record here plus one new {@code @SubscribeEvent} - and third-party trigger types registered
 * through {@link ResearchTriggerConditions} can add their own context record without touching
 * ResearchLib at all.</p>
 *
 * <p>Every context is built on the logical server only (see {@code TriggerUnlockHandler}), because
 * progress is server-owned (§6.9).</p>
 */
public interface TriggerContext {

    /** How an item was obtained, for the item-shaped triggers. */
    enum ItemAction {
        /** {@code PlayerEvent.ItemCraftedEvent}. */
        CRAFT,
        /** {@code PlayerEvent.ItemPickupEvent} - picked up off the ground. */
        PICKUP,
        /** {@code PlayerEvent.ItemSmeltedEvent} - taken out of a furnace/blast furnace/smoker result slot. */
        SMELT
    }

    /** What a player did to a block, for the block-shaped triggers. */
    enum BlockAction {
        /** {@code BlockEvent.BreakEvent}. */
        MINE,
        /** {@code BlockEvent.EntityPlaceEvent}. */
        PLACE
    }

    record ItemContext(ItemAction action, ItemStack stack) implements TriggerContext {
    }

    record BlockContext(BlockAction action, BlockState state) implements TriggerContext {
    }

    /** A living entity killed by the player ({@code LivingDeathEvent}); {@code type} is the victim's. */
    record EntityKillContext(net.minecraft.world.entity.EntityType<?> type) implements TriggerContext {
    }

    /** The player arrived in {@code dimension} ({@code PlayerEvent.PlayerChangedDimensionEvent#getTo}). */
    record DimensionContext(ResourceKey<Level> dimension) implements TriggerContext {
    }
}
