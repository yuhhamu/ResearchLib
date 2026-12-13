package com.yuhhamu.researchlib.mixin;

import blusunrize.immersiveengineering.api.crafting.AlloyRecipe;
import blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe;
import blusunrize.immersiveengineering.api.crafting.BlastFurnaceRecipe;
import blusunrize.immersiveengineering.api.crafting.BottlingMachineRecipe;
import blusunrize.immersiveengineering.api.crafting.ClocheRecipe;
import blusunrize.immersiveengineering.api.crafting.CokeOvenRecipe;
import blusunrize.immersiveengineering.api.crafting.CrusherRecipe;
import blusunrize.immersiveengineering.api.crafting.FermenterRecipe;
import blusunrize.immersiveengineering.api.crafting.MetalPressRecipe;
import blusunrize.immersiveengineering.api.crafting.MixerRecipe;
import blusunrize.immersiveengineering.api.crafting.RefineryRecipe;
import blusunrize.immersiveengineering.api.crafting.SawmillRecipe;
import blusunrize.immersiveengineering.api.crafting.SqueezerRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {AlloyRecipe.class, ArcFurnaceRecipe.class, BlastFurnaceRecipe.class, BottlingMachineRecipe.class,
        ClocheRecipe.class, CokeOvenRecipe.class, CrusherRecipe.class, FermenterRecipe.class, MetalPressRecipe.class,
        MixerRecipe.class, RefineryRecipe.class, SawmillRecipe.class, SqueezerRecipe.class}, remap = false)
public abstract class IEFindRecipeMixin {

    @Inject(method = "findRecipe*", at = @At("RETURN"), cancellable = true)
    private static void researchlib$skipLocked(CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() instanceof Recipe<?> recipe && GenericCraftGate.isLocked(recipe)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(null);
        }
    }
}
