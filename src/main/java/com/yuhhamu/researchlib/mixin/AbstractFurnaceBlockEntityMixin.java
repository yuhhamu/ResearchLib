package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.vanilla.VanillaStationCraftGate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gates {@code AbstractFurnaceBlockEntity#canBurn} (design doc §12.5, Mixin introduction
 * 2026-08-14) — the single private choke-point method vanilla's {@code serverTick} calls both to
 * decide whether to light the furnace and whether to finish cooking. Target method + descriptor
 * were verified two ways before writing this class: reading the real decompiled 1.20.1 source, and
 * running {@code javap} against the exact pinned Forge 47.4.6 official-mapped jar (not guessed, not
 * carried over from an earlier/close-but-different Forge patch version). Covers {@code
 * FurnaceBlockEntity}, {@code BlastFurnaceBlockEntity}, and {@code SmokerBlockEntity} in one Mixin,
 * since none of the three overrides {@code canBurn} (also verified by reading their real source).
 *
 * <p>Forces a {@code false} return (cancelling both the "start burning" and "finish cooking" call
 * sites within {@code serverTick}) exactly when {@link VanillaStationCraftGate#isLocked} says the
 * recipe that would be produced is locked for this furnace's tracked placer scope; otherwise runs
 * unmodified. This is the high-confidence half of the furnace-family/campfire Mixin introduction —
 * see {@code CampfireBlockEntityMixin}'s Javadoc for the lower-confidence campfire counterpart.
 * {@code VanillaStationCraftGate} moved to {@code core.compat.vanilla} 2026-08-14 (design doc
 * §12.7, placer-scope tracking generalized for future mod compats) — only the import changed here.</p>
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin {

    @Inject(
            method = "canBurn(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/item/crafting/Recipe;Lnet/minecraft/core/NonNullList;I)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void researchlib$gateCanBurn(RegistryAccess registryAccess, Recipe<?> recipe, NonNullList<ItemStack> items, int maxStackSize, CallbackInfoReturnable<Boolean> cir) {
        if (recipe == null) {
            return;
        }
        if (VanillaStationCraftGate.isLocked((BlockEntity) (Object) this, recipe.getId())) {
            cir.setReturnValue(false);
        }
    }
}
