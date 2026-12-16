package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedcore.upgrades.ITickableUpgrade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BackpackItem.class, remap = false)
public abstract class SophBackpackTickMixin {

    private static final String UPGRADE_TICK = "lambda$inventoryTick$16(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/p3pp3rf1y/sophisticatedcore/upgrades/ITickableUpgrade;)V";

    @Inject(method = UPGRADE_TICK, at = @At("HEAD"))
    private static void researchlib$enterHolder(Level level, Player player, ITickableUpgrade upgrade, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            GenericCraftGate.enterPlayer(serverPlayer);
        } else {
            GenericCraftGate.enterNothing();
        }
    }

    @Inject(method = UPGRADE_TICK, at = @At("RETURN"))
    private static void researchlib$exitHolder(Level level, Player player, ITickableUpgrade upgrade, CallbackInfo ci) {
        GenericCraftGate.exit();
    }
}
