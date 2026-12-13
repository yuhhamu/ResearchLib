package com.yuhhamu.researchlib.mixin;

import com.refinedmods.refinedstorage.apiimpl.autocrafting.CraftingPattern;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CraftingPattern.class, remap = false)
public interface RSCraftingPatternAccessor {

    @Accessor("recipe")
    CraftingRecipe researchlib$recipe();
}
