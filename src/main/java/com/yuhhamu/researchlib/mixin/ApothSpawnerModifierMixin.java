package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spawner modifiers are read with getAllRecipesFor. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.spawn.modifiers.SpawnerModifier", remap = false)
public abstract class ApothSpawnerModifierMixin {

    @Inject(method = "matches(Ldev/shadowsoffire/apotheosis/spawn/spawner/ApothSpawnerTile;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void researchlib$skipLocked(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GenericCraftGate.isLocked((Recipe<?>) (Object) this)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(false);
        }
    }
}
