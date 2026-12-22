package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vazkii.botania.common.crafting.BotaniaRecipeTypes;

import java.util.LinkedHashMap;
import java.util.Map;

@Mixin(value = BotaniaRecipeTypes.class, remap = false)
public abstract class BotaniaRecipeTypesMixin {

    @Inject(method = "getRecipes", at = @At("RETURN"), cancellable = true)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void researchlib$unlockedOnly(Level level, RecipeType type, CallbackInfoReturnable<Map> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        Map<ResourceLocation, Recipe<?>> all = cir.getReturnValue();
        Map<ResourceLocation, Recipe<?>> out = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Recipe<?>> entry : all.entrySet()) {
            if (!GenericCraftGate.isLockedUnmatched(entry.getValue().getId())) {
                out.put(entry.getKey(), entry.getValue());
            }
        }
        if (out.size() != all.size()) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(out);
        }
    }
}
