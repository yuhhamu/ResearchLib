package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.compat.sophisticated.SophCompacting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedcore.upgrades.compacting.CompactingUpgradeWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = CompactingUpgradeWrapper.class, remap = false)
public abstract class SophCompactingUpgradeMixin {

    @Inject(method = "getCompactingDefinition(Lnet/minecraft/world/item/ItemStack;)Ljava/util/Optional;",
            at = @At("RETURN"), cancellable = true)
    private void researchlib$hideLocked(ItemStack stack, CallbackInfoReturnable<Optional<?>> cir) {
        Optional<?> definition = cir.getReturnValue();
        if (definition == null || definition.isEmpty() || !GenericCraftGate.hasContext()) {
            return;
        }
        ResourceLocation recipeId = SophCompacting.recipeOf(((SophCompactingDefinitionAccessor) definition.get()).researchlib$result());
        if (recipeId != null && GenericCraftGate.isLockedNow(recipeId)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(Optional.empty());
        }
    }
}
