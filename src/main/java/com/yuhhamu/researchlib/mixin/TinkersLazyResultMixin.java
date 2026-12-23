package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersGatedResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.tables.block.entity.inventory.LazyResultContainer;

import java.util.Objects;

@Mixin(value = LazyResultContainer.class, remap = false)
public abstract class TinkersLazyResultMixin {

    @Shadow
    @Final
    private LazyResultContainer.ILazyCrafter crafter;

    @Shadow
    private ItemStack result;

    @Unique
    private static final long RESEARCHLIB$RECHECK_TICKS = 20;

    @Unique
    private Player researchlib$viewer;

    @Unique
    private long researchlib$checkedAt;

    // A gated result depends on who is looking and on their research, so it cannot be cached for good.
    // It must not be dropped on every read either: recalculating resyncs the station screen.
    @Inject(method = "getResult(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"))
    private void researchlib$recheckGated(Player player, CallbackInfoReturnable<ItemStack> cir) {
        if (!(crafter instanceof TinkersGatedResult gated) || !gated.researchlib$resultGated()
                || !(crafter instanceof BlockEntity table) || table.getLevel() == null) {
            return;
        }
        Player viewer = player != null ? player : GenericCraftGate.actingPlayer();
        long now = table.getLevel().getGameTime();
        if (!Objects.equals(viewer, researchlib$viewer) || now - researchlib$checkedAt >= RESEARCHLIB$RECHECK_TICKS) {
            result = null;
            researchlib$viewer = viewer;
            researchlib$checkedAt = now;
        }
    }
}
