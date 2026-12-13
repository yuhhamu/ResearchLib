package com.yuhhamu.researchlib.core.gui;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

public final class GuiLayouts {

    private static final Map<ResourceLocation, GuiLayout> LAYOUTS = new HashMap<>();
    private static volatile Runnable startupHook = () -> { };
    private static volatile boolean hookRan;

    public static void setStartupHook(Runnable hook) {
        startupHook = hook;
        hookRan = false;
    }

    public static synchronized GuiLayout edit(ResourceLocation blockId) {
        return LAYOUTS.computeIfAbsent(blockId, k -> new GuiLayout());
    }

    public static GuiLayout get(Block block) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        return id == null ? GuiLayout.EMPTY : get(id);
    }

    public static GuiLayout get(ResourceLocation blockId) {
        if (!hookRan) {
            synchronized (GuiLayouts.class) {
                if (!hookRan) {
                    hookRan = true;
                    startupHook.run();
                }
            }
        }
        synchronized (GuiLayouts.class) {
            return LAYOUTS.getOrDefault(blockId, GuiLayout.EMPTY);
        }
    }

    private GuiLayouts() {
    }
}
