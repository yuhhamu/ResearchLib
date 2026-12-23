package com.yuhhamu.researchlib.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.item.ItemKeyring", remap = false)
public interface StorageDrawersKeyringAccessor {

    @Invoker(value = "getKey", remap = false)
    ItemStack researchlib$key();
}
