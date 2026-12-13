package com.yuhhamu.researchlib.mixin;

import com.hollingsworth.arsnouveau.common.block.tile.ScribesTile;
import com.hollingsworth.arsnouveau.common.crafting.recipes.GlyphRecipe;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ScribesTile.class, remap = false)
public abstract class ArsScribesMixin {

    @Inject(method = "setRecipe", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedGlyph(GlyphRecipe recipe, Player player, CallbackInfo ci) {
        if (recipe != null && GenericCraftGate.isLockedForPlayer(player, recipe.getId())) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("research_lib.recipe.locked"), true);
            }
            ci.cancel();
        }
    }
}
