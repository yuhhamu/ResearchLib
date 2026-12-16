package com.yuhhamu.researchlib.mixin;

import com.illusivesoulworks.polymorph.common.crafting.RecipeSelection;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

@Mixin(value = RecipeSelection.class, remap = false)
public abstract class PolymorphRecipeSelectionMixin {

    private static final String PLAYER_RECIPE = "getPlayerRecipe(Lnet/minecraft/world/inventory/AbstractContainerMenu;"
            + "Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Ljava/util/List;)Ljava/util/Optional;";

    @Inject(method = PLAYER_RECIPE, at = @At("HEAD"))
    private static <T extends Recipe<C>, C extends Container> void researchlib$enterPlayer(
            AbstractContainerMenu menu, RecipeType<T> type, C inventory, Level level, Player player, List<T> recipes,
            CallbackInfoReturnable<Optional<T>> cir) {
        if (player instanceof ServerPlayer serverPlayer) {
            GenericCraftGate.enterPlayer(serverPlayer);
        } else {
            GenericCraftGate.enterNothing();
        }
    }

    @Inject(method = PLAYER_RECIPE, at = @At("RETURN"))
    private static <T extends Recipe<C>, C extends Container> void researchlib$exitPlayer(
            AbstractContainerMenu menu, RecipeType<T> type, C inventory, Level level, Player player, List<T> recipes,
            CallbackInfoReturnable<Optional<T>> cir) {
        GenericCraftGate.exit();
    }
}
