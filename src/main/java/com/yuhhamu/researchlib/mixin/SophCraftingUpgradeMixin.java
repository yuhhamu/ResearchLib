package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.CraftingGridGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = CraftingUpgradeContainer.class, remap = false)
public abstract class SophCraftingUpgradeMixin {

    @Shadow
    private List<CraftingRecipe> matchedCraftingRecipes;

    @Inject(method = "selectCraftingResult", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLocked(int resultIndex, CallbackInfo ci) {
        Player player = ((CraftingUpgradeContainer) (Object) this).getPlayer();
        if (player instanceof ServerPlayer && matchedCraftingRecipes != null
                && resultIndex >= 0 && resultIndex < matchedCraftingRecipes.size()
                && !CraftingGridGate.allows(player, matchedCraftingRecipes.get(resultIndex))) {
            ci.cancel();
        }
    }
}
