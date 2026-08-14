package com.yuuhamu.researchlib.mixin;

import com.yuuhamu.researchlib.config.ResearchLibServerConfig;
import com.yuuhamu.researchlib.core.recipe.VanillaMenuCraftGate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Gates {@code SmithingMenu#createResult} (design doc §12.6, 2026-08-14). {@code SmithingMenu}
 * extends {@code ItemCombinerMenu}, which already declares a {@code protected final Player player}
 * field captured once at construction and held for the menu's whole per-player lifetime (same
 * reasoning as {@code StonecutterMenuMixin}, no placer-scope tracking needed).
 *
 * <p><b>Correction (2026-08-14, post-build):</b> the field is read via {@link
 * ItemCombinerMenuAccessor} rather than a direct {@code @Shadow} on this class — {@code @Shadow}
 * only sees fields declared in {@code SmithingMenu}'s own bytecode, and {@code player} is declared
 * on the superclass {@code ItemCombinerMenu} instead, which caused a boot-time
 * {@code InvalidMixinException} when first tried directly. See {@link ItemCombinerMenuAccessor}'s
 * Javadoc for the full explanation.</p>
 *
 * <p>Redirects the single {@code SmithingRecipe#assemble} call inside {@code createResult()} —
 * verified via {@code javap} against the exact pinned Forge 47.4.6 official-mapped jar to be an
 * {@code invokeinterface} on the {@code SmithingRecipe} interface (multiple concrete recipe types
 * implement it, e.g. transform/trim) — and substitutes {@link ItemStack#EMPTY} when the recipe is
 * locked. As with {@code StonecutterMenuMixin}, the redirect's receiver is the recipe itself, so no
 * local-variable capture is needed for the recipe/container/registry arguments.</p>
 */
@Mixin(SmithingMenu.class)
public abstract class SmithingMenuMixin {

    @Redirect(
            method = "createResult()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/crafting/SmithingRecipe;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"
            )
    )
    private ItemStack researchlib$gateAssemble(SmithingRecipe recipe, Container container, RegistryAccess registryAccess) {
        ItemStack result = recipe.assemble(container, registryAccess);
        if (!ResearchLibServerConfig.enableVanillaSmithingTableLock()) {
            return result;
        }
        Player player = ((ItemCombinerMenuAccessor) (Object) this).researchlib$getPlayer();
        if (VanillaMenuCraftGate.isLocked(player, recipe.getId())) {
            return ItemStack.EMPTY;
        }
        return result;
    }
}
