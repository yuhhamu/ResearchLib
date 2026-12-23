package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.event.TriggerUnlockHandler;
import com.yuhhamu.researchlib.core.lock.BlockLockKind;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Carry On places a carried block with {@code setBlockAndUpdate}; its {@code EntityPlaceEvent} is posted
 * before the block is there, so the PLACE lock sees air. The lock is applied at pickup instead (which
 * also never leaves a player stuck carrying a block that cannot be put down). The BREAK lock already
 * works through the {@code BreakEvent} Carry On posts right after this point.
 */
@Pseudo
@Mixin(targets = "tschipp.carryon.common.carry.PickupHandler", remap = false)
public abstract class CarryOnPickupMixin {

    @Inject(method = "tryPickUpBlock", cancellable = true, at = @At(value = "INVOKE",
            target = "Ljava/util/function/BiFunction;apply(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static void researchlib$refusePlaceLocked(ServerPlayer player, BlockPos pos, Level level,
                                                      BiFunction<?, ?, ?> check, CallbackInfoReturnable<Boolean> cir) {
        if (ModActionLock.deny(player, new ResourceLocation("carryon", "carry_block"))) {
            cir.setReturnValue(false);
        } else if (ElementLockEventHandler.isBlockLockedFor(player,
                BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()), BlockLockKind.PLACE)) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_block"), true);
            cir.setReturnValue(false);
        }
    }

    /**
     * Mobs ({@code carryon:carry_mob}), players ({@code carryon:carry_player}) and one
     * {@code <namespace>:carry/<path>} per entity type. Injected at the last check, after Carry On's own
     * conditions, so an ordinary right click on a mob shows nothing.
     */
    @Inject(method = "tryPickupEntity", cancellable = true, at = @At(value = "INVOKE",
            target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static void researchlib$refuseEntity(ServerPlayer player, Entity entity, Function<?, ?> check,
                                                 CallbackInfoReturnable<Boolean> cir) {
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (ModActionLock.deny(player, new ResourceLocation("carryon",
                entity instanceof Player ? "carry_player" : "carry_mob"))
                || ModActionLock.deny(player, new ResourceLocation(type.getNamespace(), "carry/" + type.getPath()))) {
            cir.setReturnValue(false);
        }
    }

    /** Lifting a block is not mining it, so the {@code mine_block} trigger must not see that event. */
    @Redirect(method = "tryPickUpBlock", at = @At(value = "INVOKE",
            target = "Ljava/util/function/BiFunction;apply(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object researchlib$notMining(BiFunction<Object, Object, Object> check, Object state, Object pos) {
        return TriggerUnlockHandler.withoutMining(() -> check.apply(state, pos));
    }
}
