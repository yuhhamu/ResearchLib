package com.yuhhamu.researchlib.mixin;

import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.tile.TileEntityModificationStation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityModificationStation.class, remap = false)
public interface MekanismModificationStationAccessor {

    @Accessor("moduleSlot")
    InputInventorySlot researchlib$getModuleSlot();
}
