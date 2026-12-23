package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.PlayerRecipeGate;
import com.yuhhamu.researchlib.core.compat.irons.IronsSpellLock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The arcane anvil is hard coded: gated as a whole by the pseudo recipe id irons_spellbooks:arcane_anvil,
 * and per spell by the spell and school locks.
 */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.gui.arcane_anvil.ArcaneAnvilMenu", remap = false)
public abstract class IronsArcaneAnvilMenuMixin {

    @Unique
    private static final ResourceLocation researchlib$ARCANE_ANVIL = new ResourceLocation("irons_spellbooks", "arcane_anvil");

    @Inject(method = {"createResult", "m_6640_"}, at = @At("RETURN"))
    private void researchlib$gate(CallbackInfo ci) {
        Player player = ((ItemCombinerMenuAccessor) (Object) this).researchlib$getPlayer();
        if (PlayerRecipeGate.isLocked(player, researchlib$ARCANE_ANVIL)) {
            ((AbstractContainerMenu) (Object) this).getSlot(2).set(ItemStack.EMPTY);
            return;
        }
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        ItemStack result = menu.getSlot(2).getItem();
        if (!result.isEmpty() && (IronsSpellLock.deniesAnvil(player, menu.getSlot(0).getItem(), result)
                || IronsSpellLock.deniesAnvil(player, menu.getSlot(1).getItem(), result))) {
            menu.getSlot(2).set(ItemStack.EMPTY);
        }
    }
}
