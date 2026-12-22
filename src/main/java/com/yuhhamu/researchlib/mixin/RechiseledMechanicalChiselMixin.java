package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.rechiseled.RechiseledGate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Locked targets leave the mechanical chisel's candidate list; with none left the item passes through. */
@Pseudo
@Mixin(targets = "com.supermartijn642.rechiseled.create.mechanical_chisel.MechanicalChiselBlockEntity", remap = false)
public abstract class RechiseledMechanicalChiselMixin {

    @Inject(method = "getRecipes", at = @At("RETURN"), cancellable = true)
    private void researchlib$unlockedOnly(CallbackInfoReturnable<List<ItemStack>> cir) {
        cir.setReturnValue(RechiseledGate.unlockedTargets((BlockEntity) (Object) this, cir.getReturnValue()));
    }
}
