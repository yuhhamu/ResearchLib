package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.mekanism.MekanismModuleStages;
import mekanism.api.gear.ModuleData;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.tile.TileEntityModificationStation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The station compares the installed count with the maximum before adding another copy of a module. */
@Mixin(value = TileEntityModificationStation.class, remap = false)
public abstract class MekanismModificationStationMixin {

    @Shadow
    InputInventorySlot moduleSlot;

    @Redirect(method = "onUpdateServer",
            at = @At(value = "INVOKE", target = "Lmekanism/api/gear/ModuleData;getMaxStackSize()I"))
    private int researchlib$capLockedStages(ModuleData<?> data) {
        return MekanismModuleStages.cap(moduleSlot.getStack(), (BlockEntity) (Object) this, data.getMaxStackSize());
    }
}
