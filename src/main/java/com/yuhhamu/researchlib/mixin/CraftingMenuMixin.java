package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * §90: the shield + banner crafting ({@code minecraft:shield_decoration}) is a special recipe, which
 * vanilla's recipe-book / doLimitedCrafting gate never applies to - so it is refused here, at the
 * one place the crafting grid (3x3 and the inventory's 2x2) decides whether a result may be shown.
 */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {

    @Redirect(method = "slotChangedCraftingGrid",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/inventory/ResultContainer;setRecipeUsed(Lnet/minecraft/world/level/Level;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/crafting/Recipe;)Z"))
    private static boolean researchlib$gateShieldDecoration(ResultContainer result, Level level, ServerPlayer player, Recipe<?> recipe) {
        if ("minecraft:shield_decoration".equals(recipe.getId().toString())
                && VanillaActionLocks.locked(player, VanillaActionLocks.SHIELD_DECORATION)) {
            return false;
        }
        return result.setRecipeUsed(level, player, recipe);
    }
}
