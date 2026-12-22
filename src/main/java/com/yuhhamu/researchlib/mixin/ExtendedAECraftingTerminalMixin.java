package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.ae2.AE2CraftGate;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ExtendedAE's own crafting terminal (crafting, smithing and stonecutting modes) is not a subclass of
 * AE2's. A locked recipe leaves the output empty, which also stops the craft click.
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.container.ContainerExCraftingTerminal", remap = false)
public abstract class ExtendedAECraftingTerminalMixin {

    @Shadow(remap = false)
    private Recipe<Container> currentRecipe;

    @Inject(method = "updateCurrentRecipeAndOutput", at = @At("TAIL"))
    private void researchlib$gateOutput(boolean forceUpdate, CallbackInfo ci) {
        if (currentRecipe == null || !ResearchLibServerConfig.enableAe2CraftingTerminalLock()) {
            return;
        }
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        for (Slot slot : menu.slots) {
            if (!"OutputResultSlot".equals(slot.getClass().getSimpleName())
                    || !(((appeng.menu.AEBaseMenu) menu).getPlayer() instanceof ServerPlayer player)) {
                continue;
            }
            if (AE2CraftGate.isRecipeLocked(player.serverLevel(),
                    ResearchScopeResolver.get().resolveScopeKey(player), currentRecipe.getId())) {
                slot.set(ItemStack.EMPTY);
            }
        }
    }
}
