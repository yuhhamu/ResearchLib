package com.yuhhamu.researchlib.mixin;

import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.slot.CraftingTermSlot;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.ae2.AE2CraftGate;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * §98 (2026-12-04): the 3x3 grid of the AE2 Crafting Terminal (and the wireless one, same menu)
 * crafted locked recipes. Like the vanilla crafting table, a locked recipe leaves the output empty;
 * {@code CraftingTermSlot#craftItem} crafts nothing from an empty output, shift-click included.
 */
@Mixin(value = CraftingTermMenu.class, remap = false)
public abstract class AE2CraftingTermMenuMixin {

    @Shadow
    private Recipe<CraftingContainer> currentRecipe;

    @Shadow
    @Final
    private CraftingTermSlot outputSlot;

    @Inject(method = "updateCurrentRecipeAndOutput", at = @At("TAIL"))
    private void researchlib$gateOutput(boolean forceUpdate, CallbackInfo ci) {
        if (currentRecipe == null || !ResearchLibServerConfig.enableAe2CraftingTerminalLock()) {
            return;
        }
        CraftingTermMenu self = (CraftingTermMenu) (Object) this;
        if (!(self.getPlayer() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (AE2CraftGate.isRecipeLocked(level, ResearchScopeResolver.get().resolveScopeKey(player), currentRecipe.getId())) {
            outputSlot.set(ItemStack.EMPTY);
        }
    }
}
