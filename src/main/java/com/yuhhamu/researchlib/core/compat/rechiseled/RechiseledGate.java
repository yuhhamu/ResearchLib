package com.yuhhamu.researchlib.core.compat.rechiseled;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Rechiseled converts with its own {@code ChiselingRecipes}, so no lock ever sees a recipe lookup.
 * A conversion into the result of a crafting / stonecutting / smelting recipe that is locked for the
 * player is refused.
 */
public final class RechiseledGate {

    public static boolean isTargetLocked(@Nullable Player player, ItemStack target) {
        return player instanceof ServerPlayer serverPlayer
                && !ResearchLibServerConfig.genericLockExcludedMods().contains("rechiseled")
                && anyLockedRecipeMakes(serverPlayer.server, target,
                        id -> GenericCraftGate.isLockedForPlayer(serverPlayer, id));
    }

    /** The mechanical chisel (Rechiseled: Create) has no player: its placer's locks apply. */
    public static List<ItemStack> unlockedTargets(BlockEntity machine, List<ItemStack> targets) {
        if (!(machine.getLevel() instanceof ServerLevel level)) {
            return targets;
        }
        return targets.stream()
                .filter(target -> !anyLockedRecipeMakes(level.getServer(), target,
                        id -> GenericCraftGate.isLockedForMachine(machine, id)))
                .collect(Collectors.toList());
    }

    private static boolean anyLockedRecipeMakes(MinecraftServer server, ItemStack target,
                                                Predicate<ResourceLocation> locked) {
        if (target.isEmpty()) {
            return false;
        }
        for (ResourceLocation id : ResearchRecipeIndex.gatedRecipeIds()) {
            Recipe<?> recipe = server.getRecipeManager().byKey(id).orElse(null);
            if ((recipe instanceof CraftingRecipe || recipe instanceof StonecutterRecipe
                    || recipe instanceof AbstractCookingRecipe)
                    && recipe.getResultItem(server.registryAccess()).is(target.getItem())
                    && locked.test(id)) {
                return true;
            }
        }
        return false;
    }

    private RechiseledGate() {
    }
}
