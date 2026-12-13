package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vazkii.botania.api.block.PetalApothecary;
import vazkii.botania.api.recipe.PetalApothecaryRecipe;
import vazkii.botania.common.block.block_entity.PetalApothecaryBlockEntity;
import vazkii.botania.common.crafting.BotaniaRecipeTypes;

@Mixin(value = PetalApothecaryBlockEntity.class, remap = false)
public abstract class BotaniaApothecaryMixin {

    @Inject(method = "collideEntityItem", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedReagent(ItemEntity item, CallbackInfoReturnable<Boolean> cir) {
        PetalApothecaryBlockEntity self = (PetalApothecaryBlockEntity) (Object) this;
        Level level = self.getLevel();
        ItemStack stack = item.getItem();
        if (level == null || level.isClientSide || stack.isEmpty() || self.getFluid() != PetalApothecary.State.WATER) {
            return;
        }
        Container inventory = self.getItemHandler();
        boolean locked = false;
        for (PetalApothecaryRecipe recipe : level.getRecipeManager().getAllRecipesFor(BotaniaRecipeTypes.PETAL_TYPE)) {
            if (!recipe.getReagent().test(stack) || !recipe.matches(inventory, level)) {
                continue;
            }
            if (!GenericCraftGate.isLocked(recipe)) {
                return;
            }
            locked = true;
        }
        if (locked) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
