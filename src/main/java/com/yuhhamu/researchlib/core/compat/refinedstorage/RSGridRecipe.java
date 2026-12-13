package com.yuhhamu.researchlib.core.compat.refinedstorage;

import net.minecraft.world.item.crafting.CraftingRecipe;
import org.jetbrains.annotations.Nullable;

public interface RSGridRecipe {

    @Nullable
    CraftingRecipe researchlib$currentRecipe();
}
