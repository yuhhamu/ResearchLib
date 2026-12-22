package com.yuhhamu.researchlib.mixin;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;

/**
 * Iron Furnaces keeps its own per-furnace {@code item -> Optional<recipe>} LRU caches, and a
 * server-wide {@code item -> has a recipe} map used to accept input items.
 *
 * <ul>
 *   <li>The per-furnace caches are cleared whenever {@link RecipeLockEpoch} changes, so a lookup
 *       that came back empty while locked is repeated after research.</li>
 *   <li>{@code canSmelt}/{@code canFactorySmelt} refuse a locked recipe even if it was cached.</li>
 *   <li>{@code hasRecipe} runs with the generic gate suspended: its result is shared by every
 *       furnace on the server, so it must not depend on one placer's research.</li>
 * </ul>
 */
@Pseudo
@Mixin(targets = "ironfurnaces.tileentity.furnaces.BlockIronFurnaceTileBase", remap = false)
public abstract class IronFurnacesTileMixin {

    @Unique
    private static final Logger researchlib$LOGGER = LogUtils.getLogger();

    @Unique
    private static final String[] researchlib$CACHES = {
            "cache", "blasting_cache", "smoking_cache", "generator_cache",
            "factory_cache", "factory_blasting_cache", "factory_smoking_cache"};

    @Unique
    private int researchlib$epoch;

    @Unique
    private long researchlib$clearedAt;

    @Inject(method = {"getCache", "getFactoryCache", "getGeneratorBurn"}, at = @At("HEAD"))
    private void researchlib$clearOnLockChange(CallbackInfoReturnable<Object> cir) {
        int now = RecipeLockEpoch.get();
        Level level = ((BlockEntity) (Object) this).getLevel();
        long time = level == null ? 0 : level.getGameTime();
        // While anything is locked the lookup is also repeated now and then, so Jade keeps its reason
        // after the contents change.
        boolean stale = !ResearchRecipeIndex.gatedRecipeIds().isEmpty() && time - researchlib$clearedAt >= 40;
        if (researchlib$epoch == now && !stale) {
            return;
        }
        researchlib$epoch = now;
        researchlib$clearedAt = time;
        try {
            for (String name : researchlib$CACHES) {
                Object value = getClass().getField(name).get(this);
                if (value instanceof Map<?, ?> map) {
                    map.clear();
                } else if (value instanceof List<?> list) {
                    for (Object element : list) {
                        ((Map<?, ?>) element).clear();
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            researchlib$LOGGER.error("Iron Furnaces recipe cache fields not found; furnaces may stay idle after research", e);
        }
    }

    @Inject(method = "canSmelt", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateSmelt(Recipe<?> recipe, CallbackInfoReturnable<Boolean> cir) {
        if (recipe != null && GenericCraftGate.isLockedForMachine((BlockEntity) (Object) this, recipe.getId())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canFactorySmelt", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateFactorySmelt(Recipe<?> recipe, int slot, CallbackInfoReturnable<Boolean> cir) {
        if (recipe != null && GenericCraftGate.isLockedForMachine((BlockEntity) (Object) this, recipe.getId())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "hasRecipe", at = @At("HEAD"))
    private void researchlib$beginSharedLookup(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.suspend();
    }

    @Inject(method = "hasRecipe", at = @At("RETURN"))
    private void researchlib$endSharedLookup(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.resume();
    }
}
