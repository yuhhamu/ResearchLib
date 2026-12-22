package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * After a load the drawer derives its tiers again, judged by the placer. A chain that came out shorter would
 * reinterpret the stored amount, so keep the saved one while research locks anything.
 */
@Pseudo
@Mixin(targets = {
        "com.buuz135.functionalstorage.block.tile.CompactingDrawerTile",
        "com.buuz135.functionalstorage.block.tile.SimpleCompactingDrawerTile"}, remap = false)
public abstract class FunctionalStorageDrawerTileMixin {

    @Shadow(remap = false)
    private boolean hasCheckedRecipes;

    @Inject(method = {
            "serverTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lcom/buuz135/functionalstorage/block/tile/CompactingDrawerTile;)V",
            "serverTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lcom/buuz135/functionalstorage/block/tile/SimpleCompactingDrawerTile;)V"},
            at = @At("HEAD"))
    private void researchlib$keepSavedTiers(CallbackInfo ci) {
        if (!ResearchRecipeIndex.gatedRecipeIds().isEmpty()) {
            hasCheckedRecipes = true;
        }
    }
}
