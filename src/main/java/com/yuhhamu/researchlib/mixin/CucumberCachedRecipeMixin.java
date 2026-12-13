package com.yuhhamu.researchlib.mixin;

import com.blakebr0.cucumber.inventory.CachedRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CachedRecipe.class, remap = false)
public abstract class CucumberCachedRecipeMixin<T extends Recipe<Container>> {

    @Shadow
    private T recipe;

    @Inject(method = "check(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"))
    private void researchlib$forgetLocked(Container inventory, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (recipe != null && GenericCraftGate.isLocked(recipe)) {
            recipe = null;
        }
    }
}
