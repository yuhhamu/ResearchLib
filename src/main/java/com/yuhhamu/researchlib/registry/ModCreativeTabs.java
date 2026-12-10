package com.yuhhamu.researchlib.registry;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ResearchLib.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = CREATIVE_TABS.register("main", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + ResearchLib.MODID))
                    .icon(() -> new ItemStack(ModItems.RESEARCH_LAB.get()))
                    .displayItems((params, output) -> {
                        if (ResearchLibCommonConfig.defaultItemsDisabled()) {
                            return;
                        }
                        output.accept(ModItems.RESEARCH_LAB.get());
                        output.accept(ModItems.RESEARCH_BENCH.get());
                        output.accept(ModItems.SPEED_MODULE_1.get());
                        output.accept(ModItems.SPEED_MODULE_2.get());
                        output.accept(ModItems.SPEED_MODULE_3.get());
                        output.accept(ModItems.PRODUCTIVITY_MODULE_1.get());
                        output.accept(ModItems.PRODUCTIVITY_MODULE_2.get());
                        output.accept(ModItems.PRODUCTIVITY_MODULE_3.get());
                        output.accept(ModItems.EFFICIENCY_MODULE_1.get());
                        output.accept(ModItems.EFFICIENCY_MODULE_2.get());
                        output.accept(ModItems.EFFICIENCY_MODULE_3.get());
                        output.accept(ModItems.PRIMITIVE_SCIENCE_PACK.get());
                        output.accept(ModItems.PROCESSED_SCIENCE_PACK.get());
                        output.accept(ModItems.METAL_SCIENCE_PACK.get());
                        output.accept(ModItems.DIMENSIONAL_SCIENCE_PACK.get());
                        output.accept(ModItems.NETHERITE_SCIENCE_PACK.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }
}
