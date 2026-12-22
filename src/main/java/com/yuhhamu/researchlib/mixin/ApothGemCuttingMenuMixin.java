package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.PlayerRecipeGate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gem cutting is hard coded (no datapack recipe): gated by the pseudo recipe id apotheosis:gem_cutting. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.adventure.socket.gem.cutting.GemCuttingMenu", remap = false)
public abstract class ApothGemCuttingMenuMixin {

    @Unique
    private static final ResourceLocation researchlib$GEM_CUTTING = new ResourceLocation("apotheosis", "gem_cutting");

    @Shadow(remap = false)
    @Final
    protected Player player;

    @Inject(method = {"clickMenuButton", "m_6366_"}, at = @At("HEAD"), cancellable = true)
    private void researchlib$gate(Player clicker, int id, CallbackInfoReturnable<Boolean> cir) {
        if (id == 0 && PlayerRecipeGate.isLocked(clicker, researchlib$GEM_CUTTING)) {
            cir.setReturnValue(false);
        }
    }
}
