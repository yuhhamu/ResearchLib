package com.yuhhamu.researchlib.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.upgrades.compression.CompressionInventoryPart$SlotDefinition", remap = false)
public interface SophStorageSlotDefinitionAccessor {

    @Accessor(value = "item", remap = false)
    ItemStack researchlib$item();
}
