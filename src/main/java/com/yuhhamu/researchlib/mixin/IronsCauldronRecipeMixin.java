package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Alchemist cauldron recipes live in the mod's own map: gated by <namespace>:alchemist_cauldron/<result item>. */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.block.alchemist_cauldron.AlchemistCauldronRecipe", remap = false)
public abstract class IronsCauldronRecipeMixin {

    @Shadow(remap = false)
    public abstract ItemStack getResult();

    /** HEAD: createOutput shrinks the inputs, so it must not run at all while locked. */
    @Inject(method = "createOutput", at = @At("HEAD"), cancellable = true)
    private void researchlib$gate(CallbackInfoReturnable<ItemStack> cir) {
        ResourceLocation result = BuiltInRegistries.ITEM.getKey(getResult().getItem());
        ResourceLocation id = new ResourceLocation(result.getNamespace(), "alchemist_cauldron/" + result.getPath());
        if (GenericCraftGate.isLockedNow(id)) {
            GenericCraftGate.noteHidden();
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
