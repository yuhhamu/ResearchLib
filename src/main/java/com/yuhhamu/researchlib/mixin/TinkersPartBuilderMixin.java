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
import slimeknights.tconstruct.library.recipe.partbuilder.IPartBuilderRecipe;
import slimeknights.tconstruct.tables.block.entity.table.PartBuilderBlockEntity;

@Mixin(value = PartBuilderBlockEntity.class, remap = false)
public abstract class TinkersPartBuilderMixin {

    @Shadow
    public abstract IPartBuilderRecipe getPartRecipe();

    @Inject(method = "calcResult", at = @At("RETURN"), cancellable = true)
    private void researchlib$withholdLocked(Player player, CallbackInfoReturnable<ItemStack> cir) {
        IPartBuilderRecipe recipe = getPartRecipe();
        if (recipe != null && GenericCraftGate.isLockedForUser(player, (BlockEntity) (Object) this, recipe.getId())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
