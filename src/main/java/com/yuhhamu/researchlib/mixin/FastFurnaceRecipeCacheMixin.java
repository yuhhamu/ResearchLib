package com.yuhhamu.researchlib.mixin;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.recipe.RecipeLockEpoch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;

/**
 * Keeps FastFurnace's per-furnace recipe cache in step with research locks.
 *
 * <p>FastFurnace adds {@code getRecipe()} to {@code AbstractFurnaceBlockEntity}. It remembers the
 * last recipe ({@code curRecipe}) and the last input that matched nothing ({@code failedMatch}), and
 * an input equal to {@code failedMatch} is never looked up again. A lookup that only failed because
 * {@code RecipeManagerMixin} hid a locked recipe would therefore keep the furnace idle after the
 * research completes. This mixin drops such a {@code failedMatch}, and clears both caches whenever
 * {@link RecipeLockEpoch} changes.</p>
 *
 * <p>The target method is merged in by FastFurnace's own mixin, so this one needs a higher priority
 * than FastFurnace's (default 1000). {@code require = 0} makes it a no-op without FastFurnace.</p>
 */
@Mixin(value = AbstractFurnaceBlockEntity.class, priority = 1500, remap = false)
public abstract class FastFurnaceRecipeCacheMixin {

    @Unique
    private static final Logger researchlib$LOGGER = LogUtils.getLogger();

    @Unique
    private static Field researchlib$curRecipe;

    @Unique
    private static Field researchlib$failedMatch;

    @Unique
    private static boolean researchlib$resolved;

    @Unique
    private int researchlib$epoch;

    @Unique
    private boolean researchlib$hiddenBefore;

    @Inject(method = "getRecipe()Lnet/minecraft/world/item/crafting/AbstractCookingRecipe;",
            at = @At("HEAD"), require = 0)
    private void researchlib$beforeCachedLookup(CallbackInfoReturnable<AbstractCookingRecipe> cir) {
        int now = RecipeLockEpoch.get();
        if (researchlib$epoch != now && researchlib$resolveCacheFields()) {
            researchlib$epoch = now;
            researchlib$set(researchlib$curRecipe, null);
            researchlib$set(researchlib$failedMatch, ItemStack.EMPTY);
            researchlib$LOGGER.debug("FastFurnace cache cleared (lock epoch {}) at {}",
                    now, ((BlockEntity) (Object) this).getBlockPos());
        }
        researchlib$hiddenBefore = GenericCraftGate.stopWatching();
    }

    @Inject(method = "getRecipe()Lnet/minecraft/world/item/crafting/AbstractCookingRecipe;",
            at = @At("RETURN"), require = 0)
    private void researchlib$afterCachedLookup(CallbackInfoReturnable<AbstractCookingRecipe> cir) {
        boolean hidden = GenericCraftGate.stopWatching();
        if (hidden || researchlib$hiddenBefore) {
            GenericCraftGate.noteHidden();
        }
        if (hidden && cir.getReturnValue() == null && researchlib$resolveCacheFields()) {
            researchlib$set(researchlib$failedMatch, ItemStack.EMPTY);
            researchlib$LOGGER.debug("FastFurnace failedMatch not kept, a locked recipe was hidden at {}",
                    ((BlockEntity) (Object) this).getBlockPos());
        }
    }

    @Unique
    private static boolean researchlib$resolveCacheFields() {
        if (!researchlib$resolved) {
            researchlib$resolved = true;
            try {
                Field curRecipe = AbstractFurnaceBlockEntity.class.getDeclaredField("curRecipe");
                Field failedMatch = AbstractFurnaceBlockEntity.class.getDeclaredField("failedMatch");
                curRecipe.setAccessible(true);
                failedMatch.setAccessible(true);
                researchlib$curRecipe = curRecipe;
                researchlib$failedMatch = failedMatch;
                researchlib$LOGGER.info("FastFurnace recipe cache hook active");
            } catch (ReflectiveOperationException e) {
                researchlib$LOGGER.error("FastFurnace recipe cache fields not found; furnaces may stay idle after research", e);
            }
        }
        return researchlib$failedMatch != null;
    }

    @Unique
    private void researchlib$set(Field field, Object value) {
        try {
            field.set(this, value);
        } catch (IllegalAccessException e) {
            researchlib$LOGGER.error("Could not reset FastFurnace recipe cache", e);
        }
    }
}
