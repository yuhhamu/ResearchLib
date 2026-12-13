package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersGatedResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.tables.block.entity.inventory.LazyResultContainer;

@Mixin(value = LazyResultContainer.class, remap = false)
public abstract class TinkersLazyResultMixin {

    @Shadow
    @Final
    private LazyResultContainer.ILazyCrafter crafter;

    @Shadow
    private ItemStack result;

    @Inject(method = "getResult(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"))
    private void researchlib$recheckGated(Player player, CallbackInfoReturnable<ItemStack> cir) {
        if (crafter instanceof TinkersGatedResult gated && gated.researchlib$resultGated()) {
            result = null;
        }
    }
}
