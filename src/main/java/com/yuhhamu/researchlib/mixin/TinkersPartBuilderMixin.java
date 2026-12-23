package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersGatedResult;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersMaterials;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.partbuilder.IPartBuilderRecipe;
import slimeknights.tconstruct.tables.block.entity.table.PartBuilderBlockEntity;

@Mixin(value = PartBuilderBlockEntity.class, remap = false)
public abstract class TinkersPartBuilderMixin implements TinkersGatedResult {

    @Unique
    private boolean researchlib$gated;

    @Shadow
    public abstract IPartBuilderRecipe getPartRecipe();

    @Inject(method = "calcResult", at = @At("RETURN"), cancellable = true)
    private void researchlib$withholdLocked(Player player, CallbackInfoReturnable<ItemStack> cir) {
        IPartBuilderRecipe recipe = getPartRecipe();
        BlockEntity table = (BlockEntity) (Object) this;
        researchlib$gated = recipe != null && GenericCraftGate.isGatedAt(table, recipe.getId());
        if (researchlib$gated && GenericCraftGate.isLockedForUser(player, table, recipe.getId())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
        ItemStack result = cir.getReturnValue();
        if (TinkersMaterials.anyGated(result)) {
            researchlib$gated = true;
            if (TinkersMaterials.isLocked(result, ItemStack.EMPTY, player, table)) {
                cir.setReturnValue(ItemStack.EMPTY);
            }
        }
    }

    @Override
    public boolean researchlib$resultGated() {
        return researchlib$gated;
    }
}
