package com.yuhhamu.researchlib.mixin;

import com.illusivesoulworks.polymorph.common.network.client.CPacketPlayerRecipeSelection;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.core.recipe.VanillaMenuCraftGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CPacketPlayerRecipeSelection.class, remap = false)
public abstract class PolymorphSelectionPacketMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private static void researchlib$refuseLocked(CPacketPlayerRecipeSelection packet, ServerPlayer player, CallbackInfo ci) {
        ResourceLocation id = packet.recipe();
        if (id != null && ResearchRecipeIndex.isGated(id) && VanillaMenuCraftGate.isLocked(player, id)) {
            ci.cancel();
        }
    }
}
