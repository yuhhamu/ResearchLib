package com.yuuhamu.researchlib.registry;

import com.yuuhamu.researchlib.ResearchLibMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ResearchLibMod.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = CREATIVE_TABS.register("main", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + ResearchLibMod.MODID))
                    .icon(() -> new ItemStack(ModItems.RESEARCH_LAB.get()))
                    .displayItems((params, output) -> output.accept(ModItems.RESEARCH_LAB.get()))
                    .build());

    private ModCreativeTabs() {
    }
}
