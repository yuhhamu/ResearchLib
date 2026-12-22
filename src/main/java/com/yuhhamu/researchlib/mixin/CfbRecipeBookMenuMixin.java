package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cooking for Blockheads crafts from its own packet, not through a result slot. Records who is
 * crafting so {@link CfbCookingRegistryMixin} can skip recipes that player has not researched.
 */
@Pseudo
@Mixin(targets = "net.blay09.mods.cookingforblockheads.menu.RecipeBookMenu", remap = false)
public abstract class CfbRecipeBookMenuMixin {

    @Shadow(remap = false)
    @Final
    private Player player;

    @Inject(method = "tryCraft", at = @At("HEAD"))
    private void researchlib$enterCrafter(CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            GenericCraftGate.enterPlayer(serverPlayer);
        }
    }

    @Inject(method = "tryCraft", at = @At("RETURN"))
    private void researchlib$exitCrafter(CallbackInfo ci) {
        if (player instanceof ServerPlayer) {
            GenericCraftGate.exit();
        }
    }
}
