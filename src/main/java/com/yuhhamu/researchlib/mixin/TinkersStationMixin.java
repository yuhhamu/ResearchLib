package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersGatedResult;
import com.yuhhamu.researchlib.core.compat.tconstruct.TinkersMaterials;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.recipe.tinkerstation.ITinkerStationRecipe;
import slimeknights.tconstruct.tables.block.entity.table.TinkerStationBlockEntity;

@Mixin(value = TinkerStationBlockEntity.class, remap = false)
public abstract class TinkersStationMixin implements TinkersGatedResult {

    @Unique
    private boolean researchlib$gated;

    @Shadow
    private ITinkerStationRecipe lastRecipe;

    @Shadow
    private String itemName;

    // The screen echoes the name back on every resync; recalculating for an unchanged name would resync again.
    @Inject(method = "setItemName", at = @At("HEAD"), cancellable = true)
    private void researchlib$ignoreUnchangedName(String name, CallbackInfo ci) {
        if (name.equals(itemName)) {
            ci.cancel();
        }
    }

    @Inject(method = "calcResult", at = @At("RETURN"), cancellable = true)
    private void researchlib$withholdLocked(Player player, CallbackInfoReturnable<ItemStack> cir) {
        BlockEntity table = (BlockEntity) (Object) this;
        researchlib$gated = lastRecipe != null && GenericCraftGate.isGatedAt(table, lastRecipe.getId());
        if (researchlib$gated && GenericCraftGate.isLockedForUser(player, table, lastRecipe.getId())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
        ItemStack result = cir.getReturnValue();
        if (TinkersMaterials.anyGated(result)) {
            researchlib$gated = true;
            // Slot 0 is the tool being modified; it is empty while a new tool is assembled.
            if (TinkersMaterials.isLocked(result, ((Container) table).getItem(0), player, table)) {
                cir.setReturnValue(ItemStack.EMPTY);
            }
        }
    }

    @Override
    public boolean researchlib$resultGated() {
        return researchlib$gated;
    }
}
