package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.recipe.VanillaMenuCraftGate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gates {@code StonecutterMenu#setupResultSlot} (design doc §12.6, 2026-08-14). Unlike the
 * furnace-family/campfire Mixins, {@code StonecutterMenu} is a per-player {@code
 * AbstractContainerMenu} (a fresh instance is constructed every time a player opens a stonecutter),
 * so no placer-scope tracking is needed — the interacting {@link Player} is captured directly from
 * the constructor's {@link Inventory} argument and held for the menu's whole lifetime.
 *
 * <p>Redirects the single {@code StonecutterRecipe#assemble} call inside the private {@code
 * setupResultSlot()} method — verified via {@code javap} against the exact pinned Forge 47.4.6
 * official-mapped jar to be an {@code invokevirtual} on the concrete {@code StonecutterRecipe}
 * class (not the {@code Recipe} interface, since {@code StonecutterRecipe} does not override {@code
 * assemble}, but {@code javac} still resolves the call against the variable's declared type) — and
 * substitutes {@link ItemStack#EMPTY} when the recipe is locked. The redirect's receiver is the
 * recipe itself, so no local-variable capture is needed (this is a materially lower-risk technique
 * than {@code CampfireBlockEntityMixin}'s redirect).</p>
 */
@Mixin(StonecutterMenu.class)
public abstract class StonecutterMenuMixin {

    @Unique
    private Player researchlib$player;

    @Inject(
            method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("RETURN")
    )
    private void researchlib$capturePlayer(int containerId, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
        this.researchlib$player = inventory.player;
    }

    @Redirect(
            method = "setupResultSlot()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/crafting/StonecutterRecipe;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"
            )
    )
    private ItemStack researchlib$gateAssemble(StonecutterRecipe recipe, Container container, RegistryAccess registryAccess) {
        ItemStack result = recipe.assemble(container, registryAccess);
        if (!ResearchLibServerConfig.enableVanillaStonecutterLock()) {
            return result;
        }
        if (this.researchlib$player != null && VanillaMenuCraftGate.isLocked(this.researchlib$player, recipe.getId())) {
            return ItemStack.EMPTY;
        }
        return result;
    }
}
