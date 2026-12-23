package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The three augment slots of an Iron Furnaces furnace; automation cannot reach them. */
@Pseudo
@Mixin(targets = {"ironfurnaces.container.slots.SlotIronFurnaceAugmentRed",
        "ironfurnaces.container.slots.SlotIronFurnaceAugmentGreen",
        "ironfurnaces.container.slots.SlotIronFurnaceAugmentBlue"}, remap = false)
public abstract class IronFurnacesAugmentSlotMixin {

    @Inject(method = {"mayPlace", "m_5857_"}, at = @At("RETURN"), cancellable = true)
    private void researchlib$refuseLockedAugment(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        BlockEntity furnace = ((Slot) (Object) this).container instanceof BlockEntity be ? be : null;
        if (cir.getReturnValueZ() && InstallLock.isLocked(stack, furnace)) {
            cir.setReturnValue(false);
        }
    }
}
