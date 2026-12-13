package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.mantle.block.entity.MantleBlockEntity;
import slimeknights.tconstruct.library.recipe.melting.IMeltingRecipe;
import slimeknights.tconstruct.smeltery.block.entity.module.MeltingModule;

@Mixin(value = MeltingModule.class, remap = false)
public abstract class TinkersMeltingMixin {

    @Shadow
    @Final
    private MantleBlockEntity parent;

    @Shadow
    private IMeltingRecipe lastRecipe;

    @Shadow
    private int requiredTime;

    @Shadow
    private ItemStack stack;

    @Unique
    private boolean researchlib$hidden;

    @Shadow
    public abstract void setStack(ItemStack stack);

    @Inject(method = "findRecipe", at = @At("HEAD"))
    private void researchlib$forgetLocked(CallbackInfoReturnable<IMeltingRecipe> cir) {
        GenericCraftGate.enterBlockEntity(parent);
        if (lastRecipe != null && GenericCraftGate.isLocked(lastRecipe)) {
            lastRecipe = null;
        }
        GenericCraftGate.startWatching();
    }

    @Inject(method = "findRecipe", at = @At("RETURN"))
    private void researchlib$rememberHidden(CallbackInfoReturnable<IMeltingRecipe> cir) {
        researchlib$hidden = GenericCraftGate.stopWatching();
        GenericCraftGate.exit();
    }

    @Inject(method = "canHeatItem", at = @At("HEAD"))
    private void researchlib$retryLocked(int temperature, CallbackInfoReturnable<Boolean> cir) {
        if (researchlib$hidden && requiredTime <= 0 && !stack.isEmpty()) {
            setStack(stack);
        }
    }
}
