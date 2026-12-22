package com.yuhhamu.researchlib.mixin;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import dev.shadowsoffire.fastsuite.AuxRecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mixin(value = AuxRecipeManager.class, remap = false)
public abstract class FastSuiteRecipeManagerMixin {

    @Unique
    private static final Logger researchlib$LOGGER = LogUtils.getLogger();

    @Unique
    private static final Set<RecipeType<?>> researchlib$LOGGED = ConcurrentHashMap.newKeySet();

    @Inject(method = "numRecipesOf", at = @At("HEAD"), cancellable = true)
    private void researchlib$keepGatedLookupsOnCallingThread(RecipeType<?> type,
                                                             CallbackInfoReturnable<Integer> cir) {
        if (!GenericCraftGate.active(type)) {
            return;
        }
        if (researchlib$LOGGED.add(type)) {
            researchlib$LOGGER.debug("research_lib: FastSuite lookup for {} runs on {} through RecipeManager",
                    type, Thread.currentThread().getName());
        }
        cir.setReturnValue(0);
    }
}
