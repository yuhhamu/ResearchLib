package com.yuhhamu.researchlib.mixin;

import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.compacting.CompactingUpgradeWrapper$CompactingDefinition", remap = false)
public interface SophCompactingDefinitionAccessor {

    @Accessor("result")
    RecipeHelper.CompactingResult researchlib$result();
}
