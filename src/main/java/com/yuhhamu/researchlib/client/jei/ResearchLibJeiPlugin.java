package com.yuhhamu.researchlib.client.jei;

import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import com.yuhhamu.researchlib.registry.ModItems;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.category.extensions.IExtendableRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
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
 * <p>Goal (§12.2): a locked-but-visible recipe (per {@code ResearchRecipeIndex}, synced to the client
 * via {@code TreeSyncPacket.recipeLinks}) shows a "研究へ" button on its JEI recipe layout; clicking it
 * opens {@code ResearchTreeScreen} focused on the unlocking node ({@link ResearchTreeFocusLink}).</p>
 *
 * <p><b>Implementation status (2026-08-14, verified against the real JEI 15.48.0.179 jar):</b> the
 * vanilla crafting category ({@link CraftingRecipe}) is decorated via
 * {@link #registerVanillaCategoryExtensions}, using JEI's predicate-based
 * {@code IExtendableRecipeCategory#addCategoryExtension} overload; §63 widened that predicate to
 * every non-special shaped/shapeless recipe (see that method's Javadoc for why) and moved the
 * "is this recipe locked right now" decision into {@link LockedCraftingCategoryExtension}, which
 * draws nothing at all for a recipe that is not currently locked. See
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
 * not-per-player-live limitation {@code ResearchRecipeIndex#isGated} already has in this class (see
 * class doc above): {@link ResearchElementIndex} is populated by the same server-side
 * {@code OnDatapackSyncEvent} hook as {@code ResearchRecipeIndex}, so this only reflects live data on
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

    /**
     * §52 (2026-09-08) fix: JEI's own {@code VanillaPlugin} already registers an extension factory
     * for {@code CraftingRecipe.class}, and {@code ExtendableRecipeCategoryHelper#addRecipeExtensionFactory}
     * rejects a second registration for the <em>same class</em> regardless of filter
     * ({@code IllegalArgumentException: A Recipe Extension Factory has already been registered for
     * 'net.minecraft.world.item.crafting.CraftingRecipe'} - seen in every client log since §12.4;
     * JEI caught it per-plugin, so the "研究へ" button never appeared). Registering per concrete
     * vanilla class instead is both accepted and preferred by JEI's resolver, which picks the
     * handler whose class exactly matches {@code recipe.getClass()} before falling back to
     * superclass handlers - so for a gated {@code ShapedRecipe}/{@code ShapelessRecipe} ours wins,
     * and for everything else our filter declines and JEI's default extension is used as before.
     * Mod-specific {@code CraftingRecipe} subclasses are not covered (they fall back to JEI's
     * default extension without the button) - acceptable, no gated recipe in this repo uses one.
     *
     * <p><b>§63 (2026-09-08): the filter is no longer {@code ResearchRecipeIndex#isGated}.</b> Two
     * reasons, both found by reading the real JEI 15.48.0.179 bytecode:
     * <ul>
     *   <li>{@code ExtendableRecipeCategoryHelper#getOptionalRecipeExtension} <b>caches the resolved
     *       extension per recipe instance in an {@code IdentityHashMap}</b>, so the filter is
     *       evaluated exactly once per recipe - at whatever moment JEI first asks about it, which
     *       includes its own {@code isHandled} pass while it categorises recipes on startup. A filter
     *       reading data that arrives over the network (or, worse, a server-side index that is empty
     *       on a dedicated-server client - {@code ResearchRecipeIndex} is server state and only
     *       readable client-side in singleplayer) could therefore latch "not gated" for the whole
     *       session.</li>
     *   <li>Attaching the extension unconditionally costs nothing: this class extends JEI's own
     *       {@code CraftingCategoryExtension} and overrides only {@code drawInfo}/
     *       {@code getTooltipStrings}/{@code handleInput}, none of which JEI's version implements, and
     *       all three no-op for a recipe that is not currently locked.</li>
     * </ul>
     * The predicate mirrors JEI's own registration for {@code CraftingRecipe.class}
     * ({@code recipe -> !recipe.isSpecial()}, confirmed by javap), so the set of recipes handled is
     * unchanged; only which class handles the concrete shaped/shapeless ones is. Deciding "locked or
     * not" moved into {@link LockedCraftingCategoryExtension}, where it is re-evaluated per frame
     * against {@code ClientRecipeLockView} - which is also what makes the marker disappear the moment
     * the research finishes, instead of only after a JEI reload.
     */
    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        IExtendableRecipeCategory<CraftingRecipe, ICraftingCategoryExtension> craftingCategory = registration.getCraftingCategory();
        craftingCategory.addCategoryExtension(
                ShapedRecipe.class,
                recipe -> !recipe.isSpecial(),
                LockedCraftingCategoryExtension::new
        );
        craftingCategory.addCategoryExtension(
                ShapelessRecipe.class,
                recipe -> !recipe.isSpecial(),
                LockedCraftingCategoryExtension::new
        );
    }

    /**
     * §65 (2026-09-08, user request: 「"レシピをブックマークに追加"の上に、"関連するノードを表示"ボタンを作成して
     * ください」): registers {@link ResearchNodeRecipeButton} so a locked recipe gets a ResearchLib button
     * in JEI's own side-button column, one slot above the bookmark button. {@code addRecipeButtonFactory}
     * is JEI's official API for this ({@code IAdvancedRegistration}, @since 15.38.0 - javap-verified
     * against the 15.48.0.179 jar this project builds against and ships in the test client); no Mixin
     * into JEI internals is involved. Note the method is a {@code default} no-op on the interface, so
     * on a hypothetical older JEI that predates 15.38.0 this call simply does nothing instead of
     * failing - the §63 badge stays as the fallback affordance either way.
     */
    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        registration.addRecipeButtonFactory(new ResearchNodeRecipeButton(registration.getJeiHelpers().getGuiHelper()));
        // §73.15 (2026-09-12, user report「ロック自体は問題ないが、やはりJEIにロック表示が出ない」): brewing has no
        // IExtendableRecipeCategory of its own - §24.2.1 recorded that as the reason JEI integration was
        // skipped for research_lib:brewing - but addRecipeCategoryDecorator (@since 15.38.0, javap-verified
        // against the 15.48.0.179 jar) works for any category. Like addRecipeButtonFactory above it is a
        // default no-op on older JEI, so this degrades to "no badge" rather than failing.
        registration.addRecipeCategoryDecorator(RecipeTypes.BREWING, new LockedBrewingCategoryDecorator());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        // §38 (2026-08-17): stash the runtime so ResearchLibJeiRuntime#openRecipesFor can jump JEI to a
        // given item's recipe screen from ResearchTreeScreen's detail panel click handling.
        ResearchLibJeiRuntime.setRuntime(jeiRuntime);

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

        if (ResearchLibCommonConfig.defaultItemsDisabled()) {
            ModItems.ITEMS.getEntries().forEach(entry -> hiddenStacks.add(new ItemStack(entry.get())));
        }

        if (!hiddenStacks.isEmpty()) {
            ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hiddenStacks);
        }
    }

    /** §38: clears the stashed runtime (e.g. a JEI runtime reload) so a stale reference is never used. */
    @Override
    public void onRuntimeUnavailable() {
        ResearchLibJeiRuntime.clearRuntime();
    }
}
