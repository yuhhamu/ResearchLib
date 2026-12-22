package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.storage.StorageCompactingGate;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/** A tier whose recipe is locked stays in the storage: nothing is dropped, it just cannot be taken out. */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.upgrades.compression.CompressionInventoryPart", remap = false)
public abstract class SophStorageCompressionMixin {

    @Shadow(remap = false)
    private Map<Integer, Object> slotDefinitions;

    @Inject(method = "extractItem(IIZLjava/util/function/ToIntFunction;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true)
    private void researchlib$holdLockedTier(int slot, int amount, boolean simulate, ToIntFunction<ItemStack> limit,
                                            CallbackInfoReturnable<ItemStack> cir) {
        Object definition = slotDefinitions.get(slot);
        if (definition == null) {
            return;
        }
        List<ItemStack> chain = new ArrayList<>();
        for (Object other : slotDefinitions.values()) {
            chain.add(((SophStorageSlotDefinitionAccessor) other).researchlib$item());
        }
        ItemStack item = ((SophStorageSlotDefinitionAccessor) definition).researchlib$item();
        if (StorageCompactingGate.tierLocked("sophisticatedstorage", item, chain)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
