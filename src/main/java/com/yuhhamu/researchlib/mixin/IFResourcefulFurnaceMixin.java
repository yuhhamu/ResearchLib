package com.yuhhamu.researchlib.mixin;

import com.buuz135.industrial.block.resourceproduction.tile.ResourcefulFurnaceTile;
import com.hrznstudio.titanium.component.inventory.SidedInventoryComponent;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ResourcefulFurnaceTile.class, remap = false)
public abstract class IFResourcefulFurnaceMixin {

    @Shadow
    private SidedInventoryComponent<ResourcefulFurnaceTile> input;

    @Shadow
    private SmeltingRecipe[] recipes;

    @Unique
    private boolean researchlib$hidden;

    @Shadow
    private void checkForRecipe(int slot) {
        throw new AssertionError();
    }

    @Inject(method = "checkForRecipe", at = @At("HEAD"))
    private void researchlib$enterSelf(int slot, CallbackInfo ci) {
        GenericCraftGate.enterBlockEntity((BlockEntity) (Object) this);
        GenericCraftGate.startWatching();
    }

    @Inject(method = "checkForRecipe", at = @At("RETURN"))
    private void researchlib$rememberHidden(int slot, CallbackInfo ci) {
        researchlib$hidden |= GenericCraftGate.stopWatching();
        GenericCraftGate.exit();
    }

    @Inject(method = "canIncrease", at = @At("HEAD"))
    private void researchlib$recheck(CallbackInfoReturnable<Boolean> cir) {
        if (recipes == null) {
            return;
        }
        for (int i = 0; i < recipes.length; i++) {
            if (recipes[i] != null && GenericCraftGate.isLocked(recipes[i])) {
                recipes[i] = null;
                researchlib$hidden = true;
            }
        }
        if (researchlib$hidden) {
            researchlib$hidden = false;
            for (int i = 0; i < recipes.length; i++) {
                if (recipes[i] == null && !input.getStackInSlot(i).isEmpty()) {
                    checkForRecipe(i);
                }
            }
        }
    }
}
