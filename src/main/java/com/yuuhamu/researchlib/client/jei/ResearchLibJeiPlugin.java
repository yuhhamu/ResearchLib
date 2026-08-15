package com.yuuhamu.researchlib.client.jei;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.category.extensions.IExtendableRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI integration (design doc §12.2-§12.3). JEI is a recommended/optional dependency
 * ({@code mods.toml}, §12.3) — this class is only ever loaded and constructed by JEI itself via the
 * {@link JeiPlugin} service annotation ({@code META-INF/services/mezz.jei.api.IModPlugin}), so
 * ResearchLib never touches JEI classes on the main mod-loading path and stays fully functional with
 * JEI absent.
 *
 * <p>Goal (§12.2): a locked-but-visible recipe (per {@link ResearchRecipeIndex}, synced to the client
 * via {@code TreeSyncPacket.recipeLinks}) shows a "研究へ" button on its JEI recipe layout; clicking it
 * opens {@code ResearchTreeScreen} focused on the unlocking node ({@link ResearchTreeFocusLink}).</p>
 *
 * <p><b>Implementation status (2026-08-14, verified against the real JEI 15.48.0.179 jar):</b> the
 * vanilla crafting category ({@link CraftingRecipe}) is decorated via
 * {@link #registerVanillaCategoryExtensions}, using JEI's predicate-based
 * {@code IExtendableRecipeCategory#addCategoryExtension} overload so only recipes
 * {@link ResearchRecipeIndex#isGated} get the custom {@link LockedCraftingCategoryExtension} — every
 * other recipe keeps using JEI's own default extension untouched. See
 * {@link LockedCraftingCategoryExtension}'s Javadoc for the actual button rendering/click handling and
 * the documented internal-API risk of that approach. This covers vanilla crafting-table recipes only;
 * ResearchLib-owned machine recipes are not registered through JEI's vanilla crafting category at all
 * (they use their own {@code IRecipeCategory}, out of scope for this class as written), and other
 * recipe types (furnace/smoking/etc.) are not yet decorated — left as a follow-up, not attempted here
 * to avoid guessing at categories this session had no need to touch.</p>
 *
 * <p><b>§14.3 addition (2026-08-15, verified against the same jar via {@code javap}):</b>
 * {@link #onRuntimeAvailable} removes every item/block flagged {@code hide_from_jei} on a
 * {@code research_lib:element} lock ({@link ResearchElementIndex#itemsHiddenFromJei()}/
 * {@link ResearchElementIndex#blocksHiddenFromJei()}) from JEI's ingredient list via
 * {@link IIngredientManager#removeIngredientsAtRuntime}. This is a static, one-shot removal at
 * runtime-available time (not re-evaluated per unlock event) — consistent with the same
 * not-per-player-live limitation {@link ResearchRecipeIndex#isGated} already has in this class (see
 * class doc above): {@link ResearchElementIndex} is populated by the same server-side
 * {@code OnDatapackSyncEvent} hook as {@link ResearchRecipeIndex}, so this only reflects live data on
 * an integrated server (singleplayer) where client and server share one JVM's static state; a true
 * dedicated-server client won't see this index populated at all. Blocks with no {@code BlockItem}
 * form ({@link Block#asItem()} returning {@code Items.AIR}) are silently skipped (nothing to remove
 * from an item-based ingredient list).</p>
 */
@JeiPlugin
public final class ResearchLibJeiPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_UID = new ResourceLocation(ResearchLib.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        IExtendableRecipeCategory<CraftingRecipe, ICraftingCategoryExtension> craftingCategory = registration.getCraftingCategory();
        craftingCategory.addCategoryExtension(
                CraftingRecipe.class,
                recipe -> ResearchRecipeIndex.isGated(recipe.getId()),
                LockedCraftingCategoryExtension::new
        );
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        IIngredientManager ingredientManager = jeiRuntime.getIngredientManager();

        List<ItemStack> hiddenStacks = new ArrayList<>();
        for (ResourceLocation itemId : ResearchElementIndex.itemsHiddenFromJei()) {
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                hiddenStacks.add(new ItemStack(item));
            }
        }
        for (ResourceLocation blockId : ResearchElementIndex.blocksHiddenFromJei()) {
            Block block = ForgeRegistries.BLOCKS.getValue(blockId);
            if (block != null) {
                Item blockItem = block.asItem();
                if (blockItem != net.minecraft.world.item.Items.AIR) {
                    hiddenStacks.add(new ItemStack(blockItem));
                }
            }
        }

        if (!hiddenStacks.isEmpty()) {
            ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hiddenStacks);
        }
    }
}
