package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The drawer remembers the tiers of the last item; forget them once a research unlock changes what is allowed. */
@Pseudo
@Mixin(targets = "com.jaquadro.minecraft.storagedrawers.block.tile.tiledata.FractionalDrawerGroup$FractionalStorage", remap = false)
public abstract class StorageDrawersFractionalMixin {

    @Shadow(remap = false)
    private ItemStack cacheKey;

    @Unique
    private int researchlib$epoch = -1;

    @Inject(method = "populateSlots", at = @At("HEAD"))
    private void researchlib$forgetOnLockChange(ItemStack stack, CallbackInfo ci) {
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch != now) {
            researchlib$epoch = now;
            cacheKey = ItemStack.EMPTY;
        }
    }
}
