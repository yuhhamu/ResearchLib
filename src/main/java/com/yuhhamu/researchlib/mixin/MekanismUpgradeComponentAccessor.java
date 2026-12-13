package com.yuhhamu.researchlib.mixin;

import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.TileComponentUpgrade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileComponentUpgrade.class, remap = false)
public interface MekanismUpgradeComponentAccessor {

    @Accessor("tile")
    TileEntityMekanism researchlib$getTile();
}
