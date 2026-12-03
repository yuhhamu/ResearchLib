package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.pack.PackWear;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * §84: {@code ItemStack#split} on a partly-used science pack (see {@link PackWear}).
 *
 * <p>Vanilla's split is {@code copyWithCount(n)} + {@code shrink(n)}, so the NBT - and with it the
 * top pack's wear - ends up on BOTH halves. Splitting a stack whose top was 90% used would give two
 * 90%-used packs. When something remains in the source, the split-off part takes the partly-used
 * pack with it and what stays behind is whole packs (§86, ユーザー要望「アイテムを取得するとき、耐久が
 * 減っている者から取得してください」 - before §86 it was the other way round). When the whole stack
 * is taken, nothing changes.</p>
 *
 * <p>This covers every vanilla path that splits through this one method: click-splitting in any
 * container, dropping one, hoppers taking from vanilla containers, the empty-slot branch of
 * shift-click. Only stacks that actually carry the tag are touched.</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackSplitMixin {

    @Inject(method = "split", at = @At("RETURN"))
    private void researchlib$wornPackLeavesFirst(int amount, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        ItemStack taken = cir.getReturnValue();
        if (!self.isEmpty() && PackWear.has(self)) {
            // §86: the worn pack goes with the part taken; what stays behind is whole packs.
            PackWear.clear(self);
        }
    }
}
