package com.yuhhamu.researchlib.mixin;

import appeng.crafting.pattern.AECraftingPattern;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** §98: the recipe behind an AE2 crafting pattern (AE2 keeps it private). */
@Mixin(value = AECraftingPattern.class, remap = false)
public interface AECraftingPatternAccessor {

    @Accessor("recipe")
    CraftingRecipe researchlib$getRecipe();
}
