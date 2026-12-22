package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.apotheosis.ApothReforging;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which rarity recipe {@code ApothReforgingMenuMixin}'s menu is about to use. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.apotheosis.adventure.affix.reforging.ReforgingTableTile", remap = false)
public abstract class ApothReforgingTableMixin {

    @Inject(method = "getRecipeFor", at = @At("RETURN"))
    private void researchlib$note(CallbackInfoReturnable<Object> cir) {
        ApothReforging.found(cir.getReturnValue() instanceof Recipe<?> recipe ? recipe.getId() : null);
    }
}
