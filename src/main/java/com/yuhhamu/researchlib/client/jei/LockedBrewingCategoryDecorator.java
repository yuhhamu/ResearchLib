package com.yuhhamu.researchlib.client.jei;

import com.yuhhamu.researchlib.client.ClientBrewingLockView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * §73.15 (2026-09-12, user report 「ロック自体は問題ないが、やはりJEIにロック表示が出ない」): marks a JEI
 * brewing recipe that a {@code research_lib:brewing} lock currently blocks, with the same red
 * outline + 「ロック中」 badge {@link LockedCraftingCategoryExtension} draws on a locked crafting
 * recipe.
 *
 * <p><b>Why a decorator and not a category extension.</b> JEI's extension mechanism
 * ({@code IExtendableRecipeCategory#addCategoryExtension}) exists only for the vanilla <em>crafting</em>
 * category - that is what {@code IVanillaCategoryExtensionRegistration#getCraftingCategory} hands
 * out, and there is no equivalent accessor for brewing. §24.2.1 recorded "JEI統合はスキップ" on that
 * basis. The missing piece arrived in JEI 15.38.0 as
 * {@code IAdvancedRegistration#addRecipeCategoryDecorator(RecipeType, IRecipeCategoryDecorator)},
 * which works for <em>any</em> category, brewing included. Verified with {@code javap} against the
 * real {@code jei-1.20.1-forge-15.48.0.179} jar (2026-09-12):
 * <pre>
 * public interface mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator&lt;T&gt; {
 *   public default void draw(T, IRecipeCategory&lt;T&gt;, IRecipeSlotsView, GuiGraphics, double, double);
 *   public default List&lt;Component&gt; decorateExistingTooltips(List&lt;Component&gt;, T, IRecipeCategory&lt;T&gt;, IRecipeSlotsView, double, double);
 *   public default void decorateTooltips(ITooltipBuilder, T, IRecipeCategory&lt;T&gt;, IRecipeSlotsView, double, double);
 * }
 * public interface mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe {
 *   public abstract List&lt;ItemStack&gt; getPotionInputs();  public abstract List&lt;ItemStack&gt; getIngredients();
 *   public abstract ItemStack getPotionOutput();  public abstract int getBrewingSteps();
 * }
 * </pre>
 *
 * <p><b>Matching.</b> A JEI brewing entry is a set of possible ingredients crossed with a set of
 * possible base potions, so this checks every combination and treats the card as locked if
 * <em>any</em> of them is - deliberately the same OR the server applies across the three bottle
 * slots ({@code BrewingLockEventHandler}). Erring toward "locked" is the safe direction: the card
 * then warns about a brew the stand really will refuse.</p>
 *
 * <p><b>No click target.</b> A decorator gets no input callbacks (the interface above has none), so
 * unlike the crafting badge this one is not clickable. The jump to the node is provided instead by
 * {@link ResearchNodeRecipeButton}, which §73.15 extended to brewing - it lives in JEI's own side
 * button column and does have {@code onPress}.</p>
 */
public final class LockedBrewingCategoryDecorator implements IRecipeCategoryDecorator<IJeiBrewingRecipe> {

    /**
     * §81 (2026-10-31, レビュー「{@code draw} / {@code decorateExistingTooltips} / {@code updateState} がそれぞれ
     * {@code ingredientIds()} と {@code basePotionIds()} を作り直し、カードごと・フレームごとに
     * {@code PotionUtils.getPotion}（NBT読み）＋ O(n²) 走査を行う」): 展開したキーはレシピオブジェクト自身に
     * しか依存しない（ロック状態は含まない）ので、レシピの同一性でキャッシュしても古くならない。ロック状態の判定自体は
     * {@code ClientBrewingLockView} 側のマップ引きだけなので毎フレームでよい。
     *
     * <p>JEI リロードでレシピオブジェクトが作り直されると古いエントリが残るので、件数上限を超えたら捨てる
     * （{@code WeakHashMap} は equals/hashCode 依存になり、{@code IJeiBrewingRecipe} 実装のそれに依るのを避けたい）。
     * JEI の描画/ツールティップ経路はクライアントスレッド専用なので非同期でよい。</p>
     */
    private static final Map<IJeiBrewingRecipe, BrewKeys> KEY_CACHE = new IdentityHashMap<>();
    private static final int KEY_CACHE_LIMIT = 4096;

    /** §81: 1カードが表す「賦活材料 x ベースポーション」の組み合わせ。 */
    private record BrewKeys(List<ResourceLocation> ingredients, List<Optional<ResourceLocation>> basePotions, Optional<ResourceLocation> resultPotion) {
    }

    private static BrewKeys keysOf(IJeiBrewingRecipe recipe) {
        BrewKeys cached = KEY_CACHE.get(recipe);
        if (cached != null) {
            return cached;
        }
        if (KEY_CACHE.size() >= KEY_CACHE_LIMIT) {
            KEY_CACHE.clear();
        }
        BrewKeys keys = new BrewKeys(ingredientIds(recipe), basePotionIds(recipe), resultPotionId(recipe));
        KEY_CACHE.put(recipe, keys);
        return keys;
    }

    @Override
    public void draw(IJeiBrewingRecipe recipe, IRecipeCategory<IJeiBrewingRecipe> category,
                     IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        if (!isLocked(recipe)) {
            return;
        }
        // §73.16: identical frame/chip to the crafting marker (LockedRecipeOverlay). A decorator has
        // no input callbacks, so the chip is never in a hovered state here.
        LockedRecipeOverlay.draw(guiGraphics, category.getWidth(), category.getHeight(), false);
    }

    /**
     * Appends the explanation to whatever tooltip JEI was already going to show for this card.
     * {@code decorateExistingTooltips} runs for the whole card (slots included), which is what we
     * want here: the badge is not hoverable on its own the way the crafting one is, so the
     * information has to ride along with any hover on the recipe.
     */
    @Override
    public List<Component> decorateExistingTooltips(List<Component> tooltips, IJeiBrewingRecipe recipe,
                                                    IRecipeCategory<IJeiBrewingRecipe> category,
                                                    IRecipeSlotsView recipeSlotsView, double mouseX, double mouseY) {
        if (!isLocked(recipe)) {
            return tooltips;
        }
        List<Component> lines = new ArrayList<>(tooltips);
        lines.add(Component.translatable("research_lib.jei.locked.tooltip").withStyle(ChatFormatting.RED));
        String nodeTitle = blockingNodeTitle(recipe);
        if (nodeTitle != null) {
            lines.add(Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                    .withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    /** True when any (ingredient, base potion) pair this card represents is locked right now. */
    static boolean isLocked(IJeiBrewingRecipe recipe) {
        BrewKeys keys = keysOf(recipe);
        for (ResourceLocation ingredientId : keys.ingredients()) {
            for (Optional<ResourceLocation> basePotionId : keys.basePotions()) {
                if (ClientBrewingLockView.isLocked(ingredientId, basePotionId, keys.resultPotion())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The node to send the player to, for the first locked pair found (same scan order as above). */
    static String blockingNodeTitle(IJeiBrewingRecipe recipe) {
        ResourceLocation nodeId = blockingNodeFor(recipe);
        if (nodeId == null) {
            return null;
        }
        return com.yuhhamu.researchlib.client.ClientResearchTreeData.node(nodeId) == null
                ? null
                : com.yuhhamu.researchlib.client.ClientResearchTreeData.node(nodeId).title();
    }

    static ResourceLocation blockingNodeFor(IJeiBrewingRecipe recipe) {
        BrewKeys keys = keysOf(recipe);
        for (ResourceLocation ingredientId : keys.ingredients()) {
            for (Optional<ResourceLocation> basePotionId : keys.basePotions()) {
                if (!ClientBrewingLockView.isLocked(ingredientId, basePotionId, keys.resultPotion())) {
                    continue;
                }
                ResourceLocation nodeId = ClientBrewingLockView.blockingNodeFor(ingredientId, basePotionId, keys.resultPotion());
                if (nodeId != null) {
                    return nodeId;
                }
            }
        }
        return null;
    }

    /** §81: 重複除去を {@code ArrayList#contains}（O(n²)）から {@link LinkedHashSet} に。呼ばれるのは1レシピに1度だけ。 */
    private static List<ResourceLocation> ingredientIds(IJeiBrewingRecipe recipe) {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        for (ItemStack stack : recipe.getIngredients()) {
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id != null) {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }

    private static List<Optional<ResourceLocation>> basePotionIds(IJeiBrewingRecipe recipe) {
        Set<Optional<ResourceLocation>> ids = new LinkedHashSet<>();
        for (ItemStack stack : recipe.getPotionInputs()) {
            if (stack.isEmpty()) {
                continue;
            }
            Potion potion = PotionUtils.getPotion(stack);
            ids.add(Optional.ofNullable(ForgeRegistries.POTIONS.getKey(potion)));
        }
        if (ids.isEmpty()) {
            return List.of(Optional.empty());
        }
        return List.copyOf(ids);
    }

    /** §98: the potion this card makes (a lock with result_potion only matches that output). */
    private static Optional<ResourceLocation> resultPotionId(IJeiBrewingRecipe recipe) {
        ItemStack output = recipe.getPotionOutput();
        if (output.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(output)));
    }
}
