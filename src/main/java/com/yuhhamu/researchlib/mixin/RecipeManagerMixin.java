package com.yuhhamu.researchlib.mixin;

import com.mojang.datafixers.util.Pair;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {

    @Shadow
    private <C extends Container, T extends Recipe<C>> Map<ResourceLocation, T> byType(RecipeType<T> type) {
        throw new AssertionError();
    }

    @Inject(
            method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true)
    private <C extends Container, T extends Recipe<C>> void researchlib$getRecipeFor(
            RecipeType<T> type, C container, Level level, CallbackInfoReturnable<Optional<T>> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        for (T recipe : byType(type).values()) {
            if (recipe.matches(container, level)) {
                if (!GenericCraftGate.isLocked(recipe)) {
                    cir.setReturnValue(Optional.of(recipe));
                    return;
                }
                GenericCraftGate.noteHidden();
            }
        }
        cir.setReturnValue(Optional.empty());
    }

    @Inject(
            method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true)
    private <C extends Container, T extends Recipe<C>> void researchlib$getRecipeForWithLast(
            RecipeType<T> type, C container, Level level, @Nullable ResourceLocation lastRecipe,
            CallbackInfoReturnable<Optional<Pair<ResourceLocation, T>>> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        Map<ResourceLocation, T> recipes = byType(type);
        if (lastRecipe != null) {
            T last = recipes.get(lastRecipe);
            if (last != null && last.matches(container, level)) {
                if (!GenericCraftGate.isLocked(last)) {
                    cir.setReturnValue(Optional.of(Pair.of(lastRecipe, last)));
                    return;
                }
                GenericCraftGate.noteHidden();
            }
        }
        for (Map.Entry<ResourceLocation, T> entry : recipes.entrySet()) {
            T recipe = entry.getValue();
            if (recipe.matches(container, level)) {
                if (!GenericCraftGate.isLocked(recipe)) {
                    cir.setReturnValue(Optional.of(Pair.of(entry.getKey(), recipe)));
                    return;
                }
                GenericCraftGate.noteHidden();
            }
        }
        cir.setReturnValue(Optional.empty());
    }

    @Inject(
            method = "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true)
    private <C extends Container, T extends Recipe<C>> void researchlib$getRecipesFor(
            RecipeType<T> type, C container, Level level, CallbackInfoReturnable<List<T>> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        List<T> out = new ArrayList<>();
        for (T recipe : byType(type).values()) {
            if (recipe.matches(container, level)) {
                if (GenericCraftGate.isLocked(recipe)) {
                    GenericCraftGate.noteHidden();
                } else {
                    out.add(recipe);
                }
            }
        }
        out.sort(Comparator.comparing(recipe -> recipe.getResultItem(level.registryAccess()).getDescriptionId()));
        cir.setReturnValue(out);
    }

    @Inject(
            method = "getAllRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true)
    private <C extends Container, T extends Recipe<C>> void researchlib$getAllRecipesFor(
            RecipeType<T> type, CallbackInfoReturnable<List<T>> cir) {
        if (!GenericCraftGate.fullListFilterActive() || !GenericCraftGate.active(type)) {
            return;
        }
        List<T> all = cir.getReturnValue();
        List<T> out = new ArrayList<>(all.size());
        for (T recipe : all) {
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
