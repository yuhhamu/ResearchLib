package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.pneumaticcraft.PncRecipes;
import me.desht.pneumaticcraft.common.recipes.PneumaticCraftRecipeType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(value = PneumaticCraftRecipeType.class, remap = false)
public abstract class PncRecipeTypeMixin<T> {

    @Inject(method = "getRecipes", at = @At("HEAD"))
    private void researchlib$fillUnfiltered(Level level, CallbackInfoReturnable<Map<ResourceLocation, T>> cir) {
        GenericCraftGate.suspend();
    }

    @Inject(method = "getRecipes", at = @At("RETURN"), cancellable = true)
    private void researchlib$hideLocked(Level level, CallbackInfoReturnable<Map<ResourceLocation, T>> cir) {
        GenericCraftGate.resume();
        Map<ResourceLocation, T> all = cir.getReturnValue();
        Map<ResourceLocation, T> unlocked = PncRecipes.unlockedOnly(all);
        if (unlocked != all) {
            cir.setReturnValue(unlocked);
        }
    }
}
