package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersMaterials;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.casting.ICastingRecipe;
import slimeknights.tconstruct.library.recipe.molding.MoldingRecipe;
import slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity;
import slimeknights.tconstruct.smeltery.block.entity.inventory.CastingContainerWrapper;

@Mixin(value = CastingBlockEntity.class, remap = false)
public abstract class TinkersCastingMixin {

    @Shadow
    private ICastingRecipe lastCastingRecipe;

    @Shadow
    private MoldingRecipe lastMoldingRecipe;

    @Inject(method = "findCastingRecipe", at = @At("HEAD"))
    private void researchlib$forgetLockedCasting(CallbackInfoReturnable<ICastingRecipe> cir) {
        GenericCraftGate.enterBlockEntity((BlockEntity) (Object) this);
        if (lastCastingRecipe != null && GenericCraftGate.isLocked(lastCastingRecipe)) {
            lastCastingRecipe = null;
        }
    }

    @Shadow
    @Final
    private CastingContainerWrapper castingInventory;

    @Inject(method = "findCastingRecipe", at = @At("RETURN"), cancellable = true)
    private void researchlib$exitCasting(CallbackInfoReturnable<ICastingRecipe> cir) {
        GenericCraftGate.exit();
        BlockEntity table = (BlockEntity) (Object) this;
        ICastingRecipe recipe = cir.getReturnValue();
        if (recipe != null && table.getLevel() != null && !table.getLevel().isClientSide()
                && TinkersMaterials.isLocked(recipe.assemble(castingInventory, table.getLevel().registryAccess()),
                castingInventory.getStack(), null, table)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "findMoldingRecipe", at = @At("HEAD"))
    private void researchlib$forgetLockedMolding(CallbackInfoReturnable<MoldingRecipe> cir) {
        GenericCraftGate.enterBlockEntity((BlockEntity) (Object) this);
        if (lastMoldingRecipe != null && GenericCraftGate.isLocked(lastMoldingRecipe)) {
            lastMoldingRecipe = null;
        }
    }

    @Inject(method = "findMoldingRecipe", at = @At("RETURN"))
    private void researchlib$exitMolding(CallbackInfoReturnable<MoldingRecipe> cir) {
        GenericCraftGate.exit();
    }
}
