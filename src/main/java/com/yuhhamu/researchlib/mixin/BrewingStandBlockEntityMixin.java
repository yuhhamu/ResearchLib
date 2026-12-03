package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.BrewingLockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * §73.14 (2026-09-12): makes a {@code research_lib:brewing} lock <b>visible</b>, on top of the
 * {@code PotionBrewEvent.Pre} cancel that {@link com.yuhhamu.researchlib.core.lock.BrewingLockEventHandler}
 * already performs.
 *
 * <p>The event cancel alone is a correct gate but an invisible one, and it was reported as
 * 「ロックされていない」 in実機 testing. Verified by driving a real brewing stand over RCON on the
 * test server: with the lock active the potion never changes - but the stand still runs the full
 * 400-tick timer, consumes a blaze-powder charge, then silently restarts the cycle, burning one
 * fuel charge every 20 seconds forever. From the player's chair that is indistinguishable from a
 * working brewing stand right up until they notice the bottle never changed, which is why it read
 * as "not locked at all".</p>
 *
 * <p>{@code isBrewable} is vanilla's single private choke point: {@code serverTick} consults it
 * both to decide whether to <em>start</em> a cycle (consuming fuel and setting {@code brewTime})
 * and whether to <em>finish</em> one ({@code doBrew}). Forcing {@code false} therefore stops the
 * bubbles and the arrow before they ever move and stops the fuel drain - the same "nothing happens
 * at all" signal a locked crafting recipe gives with an empty result slot. This mirrors
 * {@link AbstractFurnaceBlockEntityMixin}'s treatment of {@code canBurn} (§12.5) exactly.</p>
 *
 * <p>Mixin is justified here under known-issue #132's rule (check for a dedicated Forge event
 * first): Forge 1.20.1-47.4.6 exposes only {@code PotionBrewEvent.Pre}/{@code Post} and
 * {@code PlayerBrewedPotionEvent} for brewing - there is no "may this stand brew" event, and
 * {@code Pre} fires only at completion, i.e. after the fuel has already been spent. Target method
 * confirmed with {@code javap -p} against the pinned Forge 47.4.6 official-mapped jar:
 * {@code private static boolean isBrewable(NonNullList<ItemStack>)}.</p>
 *
 * <p>Scope, §98 (2026-12-04): {@code serverTick} is wrapped so both gates know which stand is
 * ticking ({@link BrewingLockSupport#enterStand}); the stand then uses its placer's research, like
 * furnaces. {@code isBrewable} and the {@code PotionBrewEvent} handler share
 * {@link BrewingLockSupport#isStandLocked}, so they always agree.</p>
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin {

    /** §98: tell the gates which stand is ticking (placer scope). */
    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void researchlib$enterStand(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity stand, CallbackInfo ci) {
        BrewingLockSupport.enterStand(level, pos);
    }

    @Inject(method = "serverTick", at = @At("RETURN"))
    private static void researchlib$exitStand(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity stand, CallbackInfo ci) {
        BrewingLockSupport.exitStand();
    }

    @Inject(
            method = "isBrewable(Lnet/minecraft/core/NonNullList;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void researchlib$gateIsBrewable(NonNullList<ItemStack> items, CallbackInfoReturnable<Boolean> cir) {
        // §81: records that the mixin applied (see BrewingLockSupport#warnIfBrewableGateMissing).
        BrewingLockSupport.markBrewableGateActive();
        if (!ResearchLibServerConfig.enableBrewingLock()) {
            return;
        }
        // §81 hot-path early returns live in isStandLocked (no gated brewing lock / ingredient not gated).
        if (BrewingLockSupport.isStandLocked(items)) {
            cir.setReturnValue(false);
        }
    }
}
