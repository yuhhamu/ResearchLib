package com.yuhhamu.researchlib.mixin;

import com.hrznstudio.titanium.util.RecipeUtil;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = RecipeUtil.class, remap = false)
public abstract class TitaniumRecipeUtilMixin {

    @Inject(method = "getRecipes", at = @At("RETURN"), cancellable = true)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void researchlib$unlockedOnly(Level level, RecipeType type, CallbackInfoReturnable<List> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        List<Recipe<?>> all = cir.getReturnValue();
        List<Recipe<?>> out = new ArrayList<>(all.size());
        for (Recipe<?> recipe : all) {
            if (!GenericCraftGate.isLockedUnmatched(recipe.getId())) {
                out.add(recipe);
            }
        }
        if (out.size() != all.size()) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(out);
        }
    }
}
