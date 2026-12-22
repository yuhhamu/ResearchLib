package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hoppers and pipes salvage on insertion, so the table itself (its placer) is the acting context. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.adventure.affix.salvaging.SalvagingTableTile$SalvagingItemHandler", remap = false)
public abstract class ApothSalvagingHandlerMixin {

    @Unique
    private BlockEntity researchlib$table;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void researchlib$remember(@Coerce BlockEntity table, CallbackInfo ci) {
        researchlib$table = table;
    }

    @Inject(method = "insertItem", at = @At("HEAD"))
    private void researchlib$enterInsert(int slot, ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> cir) {
        GenericCraftGate.enterBlockEntity(researchlib$table);
    }

    @Inject(method = "insertItem", at = @At("RETURN"))
    private void researchlib$exitInsert(int slot, ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> cir) {
        GenericCraftGate.exit();
    }

    @Inject(method = "isItemValid", at = @At("HEAD"))
    private void researchlib$enterValid(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.enterBlockEntity(researchlib$table);
    }

    @Inject(method = "isItemValid", at = @At("RETURN"))
    private void researchlib$exitValid(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.exit();
    }
}
