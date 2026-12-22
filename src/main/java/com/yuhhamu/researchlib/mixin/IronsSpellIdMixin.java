package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.irons.SpellIdAccess;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Lets ResearchLib read a spell id without compiling against the mod. */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.api.spells.AbstractSpell", remap = false)
public abstract class IronsSpellIdMixin implements SpellIdAccess {

    @Shadow(remap = false)
    public abstract ResourceLocation getSpellResource();

    @Override
    public ResourceLocation researchlib$spellId() {
        return getSpellResource();
    }
}
