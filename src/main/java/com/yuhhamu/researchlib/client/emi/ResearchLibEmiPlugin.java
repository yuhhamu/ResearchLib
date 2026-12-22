package com.yuhhamu.researchlib.client.emi;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuhhamu.researchlib.registry.ModItems;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;

/**
 * Native EMI integration: marks locked recipes (with a jump to the unlocking research node) and hides
 * the items ResearchLib hides from recipe viewers. EMI discovers this class through
 * {@link EmiEntrypoint}; nothing else references it, so it is never loaded without EMI.
 *
 * <p>When EMI and JEI are both installed, EMI skips every JEI plugin whose namespace belongs to a mod
 * that ships a native EMI plugin. This class therefore replaces {@code client.jei} under EMI rather
 * than adding to it, and has to cover everything that plugin does.</p>
 */
@EmiEntrypoint
public final class ResearchLibEmiPlugin implements EmiPlugin {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void register(EmiRegistry registry) {
        registry.addRecipeDecorator(new LockedRecipeDecorator());

        Set<Item> hidden = hiddenItems();
        if (!hidden.isEmpty()) {
            registry.removeEmiStacks(stack -> hidden.contains(stack.getItemStack().getItem()));
        }
        LOGGER.info("research_lib: EMI plugin registered (hidden items: {})", hidden.size());
    }

    private static Set<Item> hiddenItems() {
        Set<Item> hidden = new HashSet<>();
        for (ResourceLocation itemId : ResearchElementIndex.itemsHiddenFromJei()) {
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            if (item != null) {
                hidden.add(item);
            }
        }
        for (ResourceLocation blockId : ResearchElementIndex.blocksHiddenFromJei()) {
            Block block = ForgeRegistries.BLOCKS.getValue(blockId);
            if (block != null) {
                hidden.add(block.asItem());
            }
        }
        if (ResearchLibCommonConfig.defaultItemsDisabled()) {
            ModItems.ITEMS.getEntries().forEach(entry -> hidden.add(entry.get()));
        }
        hidden.remove(Items.AIR);
        return hidden;
    }
}
