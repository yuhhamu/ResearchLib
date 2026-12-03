package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.vanilla.VanillaStationCraftGate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Optional;

/**
 * Gates {@code CampfireBlockEntity#cookTick} (design doc §12.5, Mixin introduction 2026-08-14).
 * Unlike the furnace family, campfire's cooking logic has no "refuse to start" gate: {@code
 * placeFood} unconditionally begins a cook timer for any item, and {@code cookTick} only ever
 * consults the matching recipe at the very end, via
 * {@code quickCheck.getRecipeFor(container, level).map(recipe -> recipe.assemble(...)).orElse(itemstack)}
 * (falling back to returning the item unchanged if no recipe matches). Verified against the real
 * decompiled 1.20.1 source, and against the exact pinned Forge 47.4.6 jar's bytecode via {@code
 * javap} (confirming a single {@code invokeinterface RecipeManager$CachedCheck.getRecipeFor} call
 * site inside {@code cookTick}) before writing this Mixin.
 *
 * <p>Redirects that single {@code getRecipeFor} call site: if the found recipe is locked for the
 * block's tracked placer scope, substitutes {@code Optional.empty()} so {@code cookTick} takes the
 * same "no recipe matched" path it already has for a genuinely non-matching item — {@code
 * cookTick} keeps ticking (the item does not un-cook or freeze), it just never produces the locked
 * result, mirroring the furnace's own "withhold, don't break" behavior.</p>
 *
 * <p><b>Documented lower confidence than {@link AbstractFurnaceBlockEntityMixin}</b> (design doc
 * §12.5): this relies on Mixin's redirect-handler parameter-capture convention — appending the
 * enclosing static method's own parameters, in order, after the redirected call's
 * receiver+arguments — rather than a plain {@code @Inject} cancellation, so it is inherently more
 * sensitive to exact bytecode/Mixin-version matching than the furnace fix. Disabled by default
 * ({@code enable_vanilla_campfire_lock=false}) until confirmed working via an actual build +
 * in-game test; the furnace-family lock does not depend on this class at all and is unaffected if
 * this one needs to be revisited. {@code VanillaStationCraftGate} moved to
 * {@code core.compat.vanilla} 2026-08-14 (design doc §12.7) — only the import changed here.</p>
 */
@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {

    @Redirect(
            method = "cookTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/crafting/RecipeManager$CachedCheck;getRecipeFor(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;"
            )
    )
    private static Optional<CampfireCookingRecipe> researchlib$gateCookTickRecipe(
            RecipeManager.CachedCheck<Container, CampfireCookingRecipe> quickCheck,
            Container container,
            Level level,
            Level cookTickLevel,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfireBlockEntity) {
        Optional<CampfireCookingRecipe> found = quickCheck.getRecipeFor(container, level);
        if (found.isPresent() && VanillaStationCraftGate.isLocked(campfireBlockEntity, found.get().getId())) {
            return Optional.empty();
        }
        return found;
    }
}
