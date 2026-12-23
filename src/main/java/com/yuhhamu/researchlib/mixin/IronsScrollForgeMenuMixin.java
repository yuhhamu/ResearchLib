package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.PlayerRecipeGate;
import com.yuhhamu.researchlib.core.compat.irons.IronsSpellLock;
import com.yuhhamu.researchlib.core.compat.irons.SpellIdAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The scroll forge is hard coded: gated by the pseudo recipe id <namespace>:scroll_forge/<spell>. */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.gui.scroll_forge.ScrollForgeMenu", remap = false)
public abstract class IronsScrollForgeMenuMixin {

    @Shadow(remap = false)
    @Final
    private Slot resultSlot;

    @Unique
    private Player researchlib$player;

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("RETURN"))
    private void researchlib$remember(int containerId, Inventory inventory, BlockEntity table, CallbackInfo ci) {
        researchlib$player = inventory.player;
    }

    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void researchlib$gate(@Coerce Object spell, CallbackInfo ci) {
        if (spell instanceof SpellIdAccess access
                && (PlayerRecipeGate.isLocked(researchlib$player, SpellIdAccess.scrollForgeRecipe(access.researchlib$spellId()))
                || IronsSpellLock.deniesForge(researchlib$player, spell))) {
            resultSlot.set(ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
