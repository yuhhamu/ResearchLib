package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.block.core.tile.DissolutionChamberTile;
import com.buuz135.industrial.recipe.DissolutionChamberRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DissolutionChamberTile.class, remap = false)
public abstract class IFDissolutionChamberMixin {

    @Shadow
    private DissolutionChamberRecipe currentRecipe;

    @Unique
    private boolean researchlib$hidden;

    @Shadow
    private void checkForRecipe() {
        throw new AssertionError();
    }

    @Inject(method = "checkForRecipe", at = @At("HEAD"))
    private void researchlib$enterSelf(CallbackInfo ci) {
        GenericCraftGate.enterBlockEntity((BlockEntity) (Object) this);
        GenericCraftGate.startWatching();
    }

    @Inject(method = "checkForRecipe", at = @At("RETURN"))
    private void researchlib$rememberHidden(CallbackInfo ci) {
        researchlib$hidden = GenericCraftGate.stopWatching();
        GenericCraftGate.exit();
    }

    @Inject(method = "canIncrease", at = @At("HEAD"))
    private void researchlib$recheck(CallbackInfoReturnable<Boolean> cir) {
        if (currentRecipe != null && GenericCraftGate.isLocked(currentRecipe)) {
            currentRecipe = null;
            researchlib$hidden = true;
        }
        if (researchlib$hidden && currentRecipe == null) {
            checkForRecipe();
        }
    }
}
