package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import me.desht.pneumaticcraft.common.recipes.RecipeCache;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = RecipeCache.class, remap = false)
public abstract class PncRecipeCacheMixin {

    @Inject(method = "getCachedRecipe", at = @At("HEAD"))
    private void researchlib$fillUnfiltered(Level level, Container inv, CallbackInfoReturnable<Optional<? extends Recipe<?>>> cir) {
        GenericCraftGate.suspend();
    }

    @Inject(method = "getCachedRecipe", at = @At("RETURN"), cancellable = true)
    private void researchlib$hideLocked(Level level, Container inv, CallbackInfoReturnable<Optional<? extends Recipe<?>>> cir) {
        GenericCraftGate.resume();
        Optional<? extends Recipe<?>> found = cir.getReturnValue();
        if (found != null && found.isPresent() && GenericCraftGate.isLocked(found.get())) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(Optional.empty());
        }
    }
}
