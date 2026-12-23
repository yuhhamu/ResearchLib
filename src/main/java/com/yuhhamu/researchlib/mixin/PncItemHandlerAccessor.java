package com.yuhhamu.researchlib.mixin;

import me.desht.pneumaticcraft.common.inventory.handler.BaseItemStackHandler;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(value = BaseItemStackHandler.class, remap = false)
public interface PncItemHandlerAccessor {

    @Accessor("te")
    BlockEntity researchlib$te();
}
