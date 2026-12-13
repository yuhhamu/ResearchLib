package com.yuhhamu.researchlib.mixin;

import com.hollingsworth.arsnouveau.api.enchanting_apparatus.IEnchantingRecipe;
import com.hollingsworth.arsnouveau.common.block.tile.EnchantingApparatusTile;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EnchantingApparatusTile.class, remap = false)
public abstract class ArsApparatusMixin {

    @Inject(method = "getRecipe", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(ItemStack stack, Player player, CallbackInfoReturnable<IEnchantingRecipe> cir) {
        IEnchantingRecipe recipe = cir.getReturnValue();
        if (recipe != null && GenericCraftGate.isLockedHere(player, recipe.getId())) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(null);
        }
    }
}
