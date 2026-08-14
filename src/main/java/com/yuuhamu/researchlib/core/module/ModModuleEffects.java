package com.yuuhamu.researchlib.core.module;

import com.yuuhamu.researchlib.ResearchLib;
import net.minecraft.resources.ResourceLocation;

/** Registers the built-in module effect types under the {@code research_lib} namespace. */
public final class ModModuleEffects {

    public static void bootstrap() {
        ResearchModuleEffects.register(new ResourceLocation(ResearchLib.MODID, "speed"), BuiltinModuleEffects.SPEED);
        ResearchModuleEffects.register(new ResourceLocation(ResearchLib.MODID, "productivity"), BuiltinModuleEffects.PRODUCTIVITY);
        ResearchModuleEffects.register(new ResourceLocation(ResearchLib.MODID, "efficiency"), BuiltinModuleEffects.EFFICIENCY);
    }

    private ModModuleEffects() {
    }
}
