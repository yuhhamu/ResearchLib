package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.apotheosis.ApothReforging;
import com.yuhhamu.researchlib.core.compat.generic.PlayerRecipeGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reforging: a locked rarity recipe yields no choices (hiding the recipe itself would zero the cost instead). */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.adventure.affix.reforging.ReforgingMenu", remap = false)
public abstract class ApothReforgingMenuMixin {

    /** Menu slot indices of the three reforge choices (after the item, the material and the sigil). */
    @Unique
    private static final int researchlib$FIRST_CHOICE = 3;

    @Shadow(remap = false)
    @Final
    protected Player player;

    @Inject(method = {"slotsChanged", "m_6199_"}, at = @At("HEAD"))
    private void researchlib$forget(Container container, CallbackInfo ci) {
        ApothReforging.take();
    }

    @Inject(method = {"slotsChanged", "m_6199_"}, at = @At("RETURN"))
    private void researchlib$withholdChoices(Container container, CallbackInfo ci) {
        ResourceLocation recipeId = ApothReforging.take();
        if (recipeId != null && PlayerRecipeGate.isLocked(player, recipeId)) {
            AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
            for (int i = researchlib$FIRST_CHOICE; i < researchlib$FIRST_CHOICE + 3; i++) {
                menu.getSlot(i).set(ItemStack.EMPTY);
            }
        }
    }
}
