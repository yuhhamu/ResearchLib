package com.yuhhamu.researchlib.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.item.ItemKey", remap = false)
public interface StorageDrawersKeyAccessor {

    @Invoker(value = "isEnabled", remap = false)
    boolean researchlib$isEnabled();
}
