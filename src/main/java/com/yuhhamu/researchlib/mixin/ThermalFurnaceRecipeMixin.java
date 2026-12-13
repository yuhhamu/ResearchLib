package com.yuhhamu.researchlib.mixin;

import cofh.thermal.core.util.recipes.machine.FurnaceRecipe;
import com.yuhhamu.researchlib.core.compat.thermal.ThermalSourceRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FurnaceRecipe.class, remap = false)
public abstract class ThermalFurnaceRecipeMixin implements ThermalSourceRecipe {

    @Unique
    private ResourceLocation researchlib$sourceId;

    @Inject(method = "<init>(Lnet/minecraft/resources/ResourceLocation;IFLnet/minecraft/world/item/crafting/AbstractCookingRecipe;)V",
            at = @At("RETURN"))
    private void researchlib$rememberSource(ResourceLocation id, int energy, float experience, AbstractCookingRecipe source,
                                            CallbackInfo ci) {
        researchlib$sourceId = source.getId();
    }

    @Override
    public ResourceLocation researchlib$sourceId() {
        return researchlib$sourceId;
    }
}
