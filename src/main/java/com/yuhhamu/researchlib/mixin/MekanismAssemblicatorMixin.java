package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.common.item.ItemCraftingFormula;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityFormulaicAssemblicator.class, remap = false)
public abstract class MekanismAssemblicatorMixin {

    @Unique
    private boolean researchlib$formulaLocked;

    @Inject(method = "checkFormula()V", at = @At("HEAD"))
    private void researchlib$resetLocked(CallbackInfo ci) {
        researchlib$formulaLocked = false;
    }

    @Inject(method = "loadFormula()V", at = @At("HEAD"))
    private void researchlib$watchFormula(CallbackInfo ci) {
        GenericCraftGate.startWatching();
    }

    @Redirect(method = "loadFormula()V", at = @At(value = "INVOKE",
            target = "Lmekanism/common/item/ItemCraftingFormula;setInvalid(Lnet/minecraft/world/item/ItemStack;Z)V"))
    private void researchlib$keepLockedFormula(ItemCraftingFormula item, ItemStack stack, boolean invalid) {
        if (invalid && GenericCraftGate.hiddenSoFar()) {
            return;
        }
        item.setInvalid(stack, invalid);
    }

    @Inject(method = "loadFormula()V", at = @At("RETURN"))
    private void researchlib$rememberLocked(CallbackInfo ci) {
        researchlib$formulaLocked = GenericCraftGate.stopWatching();
    }

    @Redirect(method = "onUpdateServer()V", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/machine/TileEntityFormulaicAssemblicator;nextMode()V"))
    private void researchlib$keepAutoMode(TileEntityFormulaicAssemblicator self) {
        if (!researchlib$formulaLocked) {
            self.nextMode();
        }
    }
}
