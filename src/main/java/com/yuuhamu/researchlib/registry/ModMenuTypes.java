package com.yuuhamu.researchlib.registry;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.block.ResearchBenchMenu;
import com.yuuhamu.researchlib.block.ResearchLabMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, ResearchLib.MODID);

    public static final RegistryObject<MenuType<ResearchLabMenu>> RESEARCH_LAB = MENU_TYPES.register(
            "research_lab",
            () -> IForgeMenuType.create(ResearchLabMenu::new)
    );

    public static final RegistryObject<MenuType<ResearchBenchMenu>> RESEARCH_BENCH = MENU_TYPES.register(
            "research_bench",
            () -> IForgeMenuType.create(ResearchBenchMenu::new)
    );

    private ModMenuTypes() {
    }
}
