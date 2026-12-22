package com.yuhhamu.researchlib.core.compat.irons;

import net.minecraft.resources.ResourceLocation;

/** Implemented on Iron's {@code AbstractSpell} by {@code IronsSpellIdMixin}. */
public interface SpellIdAccess {

    ResourceLocation researchlib$spellId();

    /** The pseudo recipe id a pack locks to gate writing this spell at the scroll forge. */
    static ResourceLocation scrollForgeRecipe(ResourceLocation spell) {
        return new ResourceLocation(spell.getNamespace(), "scroll_forge/" + spell.getPath());
    }
}
