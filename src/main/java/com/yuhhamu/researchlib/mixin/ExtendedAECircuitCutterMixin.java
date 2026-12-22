package com.yuhhamu.researchlib.mixin;

import appeng.blockentity.grid.AENetworkPowerBlockEntity;
import com.yuhhamu.researchlib.core.compat.ae2.AE2Machines;
import com.yuhhamu.researchlib.core.compat.extendedae.ExtendedAEBlockable;
import com.yuhhamu.researchlib.core.compat.extendedae.ExtendedAEHosts;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Circuit Cutter reads its recipes straight from the recipe map, so the generic lock misses it. */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.tileentities.TileCircuitCutter$CutterRecipeContext", remap = false)
public abstract class ExtendedAECircuitCutterMixin {

    @Inject(method = "testRecipe(Lnet/minecraft/world/item/crafting/Recipe;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$gateRecipe(Recipe<?> recipe, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && ExtendedAEHosts.hostOf(this) instanceof AENetworkPowerBlockEntity machine
                && AE2Machines.isLocked(machine, recipe.getId())) {
            if ((Object) this instanceof ExtendedAEBlockable search) {
                search.researchlib$block();
            }
            cir.setReturnValue(false);
        }
    }
}
