package com.yuhhamu.researchlib.core.recipe;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;

import javax.annotation.Nullable;

public final class CraftingGridGate {

    private static final ResourceLocation SHIELD_DECORATION = new ResourceLocation("minecraft", "shield_decoration");

    public static boolean allows(@Nullable Player player, @Nullable Recipe<?> recipe) {
        return recipe == null || allows(player, recipe.getId());
    }

    public static boolean allows(@Nullable Player player, @Nullable ResourceLocation recipeId) {
        if (recipeId == null || !(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        if (SHIELD_DECORATION.equals(recipeId)) {
            return !VanillaActionLocks.locked(serverPlayer, VanillaActionLocks.SHIELD_DECORATION);
        }
        if (!ResearchLibServerConfig.enableVanillaCraftingTableLock() || !ResearchRecipeIndex.isGated(recipeId)) {
            return true;
        }
        return !VanillaMenuCraftGate.isLocked(serverPlayer, recipeId);
    }

    private CraftingGridGate() {
    }
}
