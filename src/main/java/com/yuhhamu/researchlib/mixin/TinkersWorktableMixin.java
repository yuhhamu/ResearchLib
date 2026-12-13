package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.worktable.IModifierWorktableRecipe;
import slimeknights.tconstruct.tables.block.entity.table.ModifierWorktableBlockEntity;

@Mixin(value = ModifierWorktableBlockEntity.class, remap = false)
public abstract class TinkersWorktableMixin {

    @Shadow
    private IModifierWorktableRecipe lastRecipe;

    @Inject(method = "calcResult", at = @At("RETURN"), cancellable = true)
    private void researchlib$withholdLocked(Player player, CallbackInfoReturnable<ItemStack> cir) {
        if (lastRecipe != null && GenericCraftGate.isLockedForUser(player, (BlockEntity) (Object) this, lastRecipe.getId())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
