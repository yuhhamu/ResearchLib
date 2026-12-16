package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.pneumaticcraft.PncRecipes;
import me.desht.pneumaticcraft.api.crafting.recipe.AssemblyRecipe;
import me.desht.pneumaticcraft.common.recipes.machine.AssemblyRecipeImpl;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Map;

@Mixin(value = AssemblyRecipeImpl.class, remap = false)
public abstract class PncAssemblyChainMixin {

    @Inject(method = "calculateAssemblyChain", at = @At("RETURN"))
    private static void researchlib$recordParts(Collection<AssemblyRecipe> drillRecipes, Collection<AssemblyRecipe> laserRecipes,
                                                CallbackInfoReturnable<Map<ResourceLocation, AssemblyRecipe>> cir) {
        Map<ResourceLocation, AssemblyRecipe> chains = cir.getReturnValue();
        for (AssemblyRecipe drill : drillRecipes) {
            for (AssemblyRecipe laser : laserRecipes) {
                ResourceLocation id = ResourceLocation.tryBuild("pneumaticcraft", drill.getId().getPath() + "_" + laser.getId().getPath());
                if (id != null && chains.containsKey(id)) {
                    PncRecipes.recordChain(id, drill.getId(), laser.getId());
                }
            }
        }
    }
}
