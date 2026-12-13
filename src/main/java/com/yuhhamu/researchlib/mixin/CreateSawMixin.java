package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = SawBlockEntity.class, remap = false)
public abstract class CreateSawMixin {

    @Inject(method = "getRecipes()Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void researchlib$dropLockedRecipes(CallbackInfoReturnable<List<? extends Recipe<?>>> cir) {
        List<? extends Recipe<?>> recipes = cir.getReturnValue();
        if (recipes == null || recipes.isEmpty()) {
            return;
        }
        List<Recipe<?>> unlocked = new ArrayList<>(recipes.size());
        for (Recipe<?> recipe : recipes) {
            if (GenericCraftGate.isLocked(recipe)) {
                GenericCraftGate.noteHidden();
            } else {
                unlocked.add(recipe);
            }
        }
        if (unlocked.size() != recipes.size()) {
            cir.setReturnValue(unlocked);
        }
    }
}
