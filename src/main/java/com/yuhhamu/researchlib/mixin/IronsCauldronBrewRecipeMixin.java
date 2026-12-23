package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

/**
 * 3.16 cauldron brews are ordinary recipes producing fluids: <namespace>:alchemist_cauldron/<fluid or byproduct>
 * gates them like the older result-item ids (the recipe's own id is already covered by RecipeManagerMixin).
 */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.recipe_types.alchemist_cauldron.BrewAlchemistCauldronRecipe", remap = false)
public abstract class IronsCauldronBrewRecipeMixin {

    @Shadow(remap = false)
    public abstract List<FluidStack> results();

    @Shadow(remap = false)
    public abstract Optional<ItemStack> byproduct();

    @Inject(method = "matches(Lio/redspace/ironsspellbooks/recipe_types/alchemist_cauldron/BrewAlchemistCauldronRecipe$Input;Lnet/minecraft/world/level/Level;)Z",
            at = @At("RETURN"), cancellable = true)
    private void researchlib$gate(@Coerce Object input, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && (results().stream().anyMatch(fluid -> researchlib$locked(BuiltInRegistries.FLUID.getKey(fluid.getFluid())))
                || byproduct().map(stack -> researchlib$locked(BuiltInRegistries.ITEM.getKey(stack.getItem()))).orElse(false))) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }

    private static boolean researchlib$locked(ResourceLocation output) {
        return GenericCraftGate.isLockedNow(
                new ResourceLocation(output.getNamespace(), "alchemist_cauldron/" + output.getPath()));
    }
}
