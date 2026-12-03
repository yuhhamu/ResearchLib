package com.yuhhamu.researchlib.client.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §38 (2026-08-17, user request: "レシピが解禁されるものは、完成品のアイコンで解禁されるものに追加して
 * ください、またそれはクリックでJEIに飛べるようにしてください"): static holder for the {@link
 * IJeiRuntime} JEI hands to {@link ResearchLibJeiPlugin} once its runtime becomes available, plus a
 * helper to jump JEI straight to a given item's recipe screen. Kept in its own class so other
 * ResearchLib code ({@code ResearchTreeScreen}'s "reveals" row click handling) can call {@link
 * #openRecipesFor} without needing any {@code mezz.jei.*} import of its own - this class's own public
 * surface ({@code openRecipesFor(ItemStack)}) never exposes a JEI type in its signature, so a caller
 * referencing this class does not by itself force resolution of any {@code mezz.jei.api.*} type; that
 * only happens once {@link #openRecipesFor} actually executes. Every real caller in this project is
 * still expected to have already checked {@code net.minecraftforge.fml.ModList.get().isLoaded("jei")}
 * first (the same compileOnly soft-dependency pattern {@code AE2CraftGate}/
 * {@code ResearchLibKubeJSPlugin} already use for their own optional dependencies) - this whole
 * {@code client.jei} package is otherwise only ever loaded because JEI itself discovers {@link
 * ResearchLibJeiPlugin} via {@code META-INF/services/mezz.jei.api.IModPlugin}.
 *
 * <p><b>API verified via javap against the real JEI jar (2026-08-17,
 * {@code jei-1.20.1-forge-15.48.0.179_mapped_official_1.20.1.jar}, same version/mapping this project's
 * existing §12.4 JEI integration was verified against):</b></p>
 * <pre>
 * public interface mezz.jei.api.runtime.IJeiRuntime {
 *   public abstract mezz.jei.api.runtime.IRecipesGui getRecipesGui();
 *   public abstract mezz.jei.api.helpers.IJeiHelpers getJeiHelpers();
 *   ...
 * }
 * public interface mezz.jei.api.runtime.IRecipesGui {
 *   public default &lt;V&gt; void show(mezz.jei.api.recipe.IFocus&lt;V&gt;);
 *   ...
 * }
 * public interface mezz.jei.api.helpers.IJeiHelpers {
 *   public abstract mezz.jei.api.recipe.IFocusFactory getFocusFactory();
 *   ...
 * }
 * public interface mezz.jei.api.recipe.IFocusFactory {
 *   public abstract &lt;V&gt; mezz.jei.api.recipe.IFocus&lt;V&gt; createFocus(
 *       mezz.jei.api.recipe.RecipeIngredientRole, mezz.jei.api.ingredients.IIngredientType&lt;V&gt;, V);
 *   ...
 * }
 * public final class mezz.jei.api.constants.VanillaTypes {
 *   public static final IIngredientTypeWithSubtypes&lt;Item, ItemStack&gt; ITEM_STACK;
 * }
 * </pre>
 * <p>{@code IIngredientTypeWithSubtypes<Item, ItemStack> extends IIngredientType<ItemStack>}
 * (also javap-verified), so {@code VanillaTypes.ITEM_STACK} is directly usable as the {@code
 * IIngredientType<ItemStack>} argument {@code createFocus} expects. This method uses {@code
 * RecipeIngredientRole.OUTPUT} because the request is "what recipe produces this item", not "what
 * recipes consume it".</p>
 */
public final class ResearchLibJeiRuntime {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile IJeiRuntime INSTANCE;

    /**
     * §81 (2026-10-31, レビュー「{@code showSingleRecipe} が全カテゴリ×全レシピを線形走査する」):
     * レシピID → それを持つ JEI カテゴリの遅延構築インデックス。最初の1回だけ従来と同じ走査コスト（全レシピに
     * {@code getRegistryName}）がかかり、以降のクリックはマップ引き＋そのカテゴリ内だけの絞り込みになる。
     * {@code null} = 未構築。JEI ランタイムの差し替え時に落とすので、古いカテゴリオブジェクトを持ち続けない。
     */
    private static volatile Map<ResourceLocation, IRecipeCategory<?>> CATEGORY_BY_RECIPE_ID;

    /** Set from {@link ResearchLibJeiPlugin#onRuntimeAvailable}. */
    static void setRuntime(IJeiRuntime runtime) {
        INSTANCE = runtime;
        CATEGORY_BY_RECIPE_ID = null;
    }

    /** Cleared from {@link ResearchLibJeiPlugin#onRuntimeUnavailable} (e.g. a JEI runtime reload). */
    static void clearRuntime() {
        INSTANCE = null;
        CATEGORY_BY_RECIPE_ID = null;
    }

    /**
     * Opens JEI's recipe screen focused on {@code stack} as a recipe OUTPUT - i.e. "what recipes
     * produce this item". A no-op if JEI's runtime isn't available yet (e.g. called before JEI
     * finishes its own startup, or JEI isn't loaded at all) or {@code stack} is empty - defensive even
     * though every real caller in this project already guards on {@code ModList.isLoaded("jei")}
     * before ever reaching this class.
     */
    public static void openRecipesFor(ItemStack stack) {
        IJeiRuntime runtime = INSTANCE;
        if (runtime == null || stack.isEmpty()) {
            return;
        }
        IFocus<ItemStack> focus = runtime.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack);
        runtime.getRecipesGui().show(focus);
    }

    /**
     * §65 (2026-09-08, user request: "ノードから、ロックしているアイテムのレシピではなく、ロックされているレシピIDを開くようにしてください"):
     * opens JEI on <b>exactly the one recipe</b> {@code recipeId} names, instead of every recipe that
     * happens to produce the same item. A research node's {@code reveals}/{@code locks} entries carry
     * concrete recipe ids (already expanded from {@code recipe_lock_group} server-side, §50.1), so
     * "which recipe does this node gate" has a single unambiguous answer that an OUTPUT focus
     * ({@link #openRecipesFor}) throws away the moment two recipes share a result item.
     *
     * <p><b>API used (javap-verified against the real jei-1.20.1-forge-15.48.0.179 jar, 2026-09-08 -
     * the same jar and method as §38's verification):</b>
     * {@code IRecipesGui#showRecipes(IRecipeCategory<T>, List<T> recipes, List<IFocus<?>> focuses)}
     * (@since 15.5.0) - JEI's own "open this exact bookmarked recipe" path
     * ({@code RecipeBookmarkElement#show}) calls it the same way. Resolving {@code recipeId} to a
     * category + recipe object uses {@code IRecipeManager#createRecipeCategoryLookup()} /
     * {@code #createRecipeLookup(RecipeType)} (both @since 9.5.0) plus
     * {@code IRecipeCategory#getRegistryName(T)} (@since 9.3.0, whose default implementation returns
     * {@code Recipe#getId()} for vanilla-recipe-backed categories). The scan is over JEI's own recipe
     * objects rather than the client {@code RecipeManager} deliberately: it also matches modded
     * categories that wrap a vanilla recipe, and it is what tells us <em>which category</em> to show.</p>
     *
     * <p>Falls back to {@link #openRecipesFor}(fallbackStack) - the pre-§65 behaviour - whenever the id
     * cannot be resolved to a JEI recipe (recipe removed by a datapack, a category that does not
     * expose registry names, JEI runtime not ready), or if anything throws. Never crashes the click.</p>
     */
    public static void openRecipe(ResourceLocation recipeId, ItemStack fallbackStack) {
        IJeiRuntime runtime = INSTANCE;
        if (runtime == null) {
            return;
        }
        if (recipeId != null) {
            try {
                if (showSingleRecipe(runtime, recipeId, fallbackStack)) {
                    return;
                }
            } catch (RuntimeException e) {
                LOGGER.debug("research_lib: could not open JEI on recipe {} directly, falling back to its result item", recipeId, e);
            }
        }
        openRecipesFor(fallbackStack);
    }


    /**
     * §73.17 (2026-09-28, checklist 946b24f8 item 3 comment 「逆にツリー画面からJEIへ移動ができない」):
     * the brewing counterpart of {@link #openRecipe} - opens JEI's <b>brewing</b> category on exactly
     * the {@code (ingredient, base potion)} combination a {@code research_lib:brewing} lock gates,
     * so a click on the research tree's brewing unlock row lands on the same card §73.15's decorator
     * marks as locked.
     *
     * <p>A JEI brewing entry is a set of possible ingredients crossed with a set of possible base
     * potions (see {@link LockedBrewingCategoryDecorator}'s Javadoc), so "the one recipe" is matched
     * the same way the decorator decides a card is locked: the ingredient must appear in {@code
     * getIngredients()}, and - only when the node actually declared a {@code base_potion} - the base
     * must appear in {@code getPotionInputs()}. A lock with no {@code base_potion} legitimately
     * covers every base, so every entry using that ingredient is shown.</p>
     *
     * <p><b>API used</b> (same javap-verified jar as {@link #openRecipe}, {@code
     * jei-1.20.1-forge-15.48.0.179}): {@code RecipeTypes.BREWING : RecipeType<IJeiBrewingRecipe>},
     * {@code IRecipeManager#createRecipeLookup(RecipeType)}, {@code
     * IRecipeManager#createRecipeCategoryLookup()} and {@code IRecipesGui#showRecipes(IRecipeCategory,
     * List, List)} - i.e. no API beyond what §65 and §73.15 already verified.</p>
     *
     * <p>Falls back, in order, to the declared {@code result_potion}'s own recipe screen and then to
     * "what uses this ingredient" ({@link #openUsagesFor}), so the click still goes somewhere useful
     * when no brewing entry matches (a datapack-removed brew, a modded stand JEI does not model).
     * Never crashes the click.</p>
     */
    public static void openBrewing(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId,
                                   Optional<ResourceLocation> resultPotionId) {
        IJeiRuntime runtime = INSTANCE;
        if (runtime == null || ingredientId == null) {
            return;
        }
        ItemStack focusStack = ItemStack.EMPTY;
        if (resultPotionId != null && resultPotionId.isPresent()) {
            Potion potion = ForgeRegistries.POTIONS.getValue(resultPotionId.get());
            if (potion != null) {
                focusStack = PotionUtils.setPotion(new ItemStack(Items.POTION), potion);
            }
        }
        try {
            if (showBrewing(runtime, ingredientId, basePotionId == null ? Optional.empty() : basePotionId, focusStack)) {
                return;
            }
        } catch (RuntimeException e) {
            LOGGER.debug("research_lib: could not open JEI on the brewing entry for {}, falling back", ingredientId, e);
        }
        if (!focusStack.isEmpty()) {
            openRecipesFor(focusStack);
            return;
        }
        Item ingredient = ForgeRegistries.ITEMS.getValue(ingredientId);
        if (ingredient != null) {
            openUsagesFor(new ItemStack(ingredient));
        }
    }

    /**
     * §73.17: the INPUT-focus mirror of {@link #openRecipesFor} - "what recipes <em>use</em> this
     * item", JEI's usage screen. Used only as {@link #openBrewing}'s last-resort fallback, where the
     * only thing known for certain is the ingredient (asking "what produces this ingredient" would
     * be the wrong question there).
     */
    public static void openUsagesFor(ItemStack stack) {
        IJeiRuntime runtime = INSTANCE;
        if (runtime == null || stack == null || stack.isEmpty()) {
            return;
        }
        IFocus<ItemStack> focus = runtime.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, stack);
        runtime.getRecipesGui().show(focus);
    }

    /** Shows every brewing entry matching {@code (ingredientId, basePotionId)}; false if there are none. */
    private static boolean showBrewing(IJeiRuntime runtime, ResourceLocation ingredientId,
                                       Optional<ResourceLocation> basePotionId, ItemStack focusStack) {
        IRecipeManager manager = runtime.getRecipeManager();
        List<IJeiBrewingRecipe> matches = manager.createRecipeLookup(RecipeTypes.BREWING).includeHidden().get()
                .filter(recipe -> brewingMatches(recipe, ingredientId, basePotionId))
                .toList();
        if (matches.isEmpty()) {
            return false;
        }
        IRecipeCategory<IJeiBrewingRecipe> category = brewingCategory(manager);
        if (category == null) {
            return false;
        }
        List<IFocus<?>> focuses = new ArrayList<>(1);
        if (focusStack != null && !focusStack.isEmpty()) {
            focuses.add(runtime.getJeiHelpers().getFocusFactory()
                    .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, focusStack));
        }
        runtime.getRecipesGui().showRecipes(category, matches, focuses);
        return true;
    }

    /** The registered category object for {@link RecipeTypes#BREWING} (needed by {@code showRecipes}). */
    @SuppressWarnings("unchecked")
    private static IRecipeCategory<IJeiBrewingRecipe> brewingCategory(IRecipeManager manager) {
        for (IRecipeCategory<?> category : manager.createRecipeCategoryLookup().includeHidden().get().toList()) {
            if (RecipeTypes.BREWING.equals(category.getRecipeType())) {
                return (IRecipeCategory<IJeiBrewingRecipe>) category;
            }
        }
        return null;
    }

    /** The same ingredient x base-potion scan {@link LockedBrewingCategoryDecorator} uses to decide "locked". */
    private static boolean brewingMatches(IJeiBrewingRecipe recipe, ResourceLocation ingredientId,
                                          Optional<ResourceLocation> basePotionId) {
        boolean ingredientHit = false;
        for (ItemStack stack : recipe.getIngredients()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (ingredientId.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
                ingredientHit = true;
                break;
            }
        }
        if (!ingredientHit) {
            return false;
        }
        if (basePotionId.isEmpty()) {
            return true;
        }
        for (ItemStack stack : recipe.getPotionInputs()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (basePotionId.get().equals(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(stack)))) {
                return true;
            }
        }
        return false;
    }

    /** Finds the one JEI category that owns {@code recipeId} and shows just that recipe. */
    private static boolean showSingleRecipe(IJeiRuntime runtime, ResourceLocation recipeId, ItemStack focusStack) {
        IRecipeManager manager = runtime.getRecipeManager();
        // §81: 従来はクリックごとに全カテゴリ×全レシピを走査していた（大型 modpack で体感できる重さ）。
        Map<ResourceLocation, IRecipeCategory<?>> index = CATEGORY_BY_RECIPE_ID;
        if (index == null) {
            index = buildRecipeIdIndex(manager);
            CATEGORY_BY_RECIPE_ID = index;
        }
        IRecipeCategory<?> category = index.get(recipeId);
        return category != null && showFromCategory(runtime, manager, category, recipeId, focusStack);
    }

    /** §81: レシピID → カテゴリのインデックスを作る。同じIDを複数カテゴリが名乗る場合は先に見つけた方を採る
     * （従来の線形走査も先頭マッチで返していたので挙動は変わらない）。 */
    private static Map<ResourceLocation, IRecipeCategory<?>> buildRecipeIdIndex(IRecipeManager manager) {
        Map<ResourceLocation, IRecipeCategory<?>> index = new HashMap<>();
        for (IRecipeCategory<?> category : manager.createRecipeCategoryLookup().includeHidden().get().toList()) {
            indexCategory(manager, category, index);
        }
        return index;
    }

    /** Captures the category's recipe type parameter so the lookup type-checks (same trick as {@link #showFromCategory}). */
    private static <T> void indexCategory(IRecipeManager manager, IRecipeCategory<T> category,
                                          Map<ResourceLocation, IRecipeCategory<?>> index) {
        manager.createRecipeLookup(category.getRecipeType()).includeHidden().get().forEach(recipe -> {
            ResourceLocation id = registryNameOrNull(category, recipe);
            if (id != null) {
                index.putIfAbsent(id, category);
            }
        });
    }

    /** Captures the category's recipe type parameter so {@code showRecipes} type-checks. */
    private static <T> boolean showFromCategory(IJeiRuntime runtime, IRecipeManager manager, IRecipeCategory<T> category,
                                                ResourceLocation recipeId, ItemStack focusStack) {
        List<T> matches = manager.createRecipeLookup(category.getRecipeType()).includeHidden().get()
                .filter(recipe -> recipeId.equals(registryNameOrNull(category, recipe)))
                .toList();
        if (matches.isEmpty()) {
            return false;
        }
        // An OUTPUT focus on the already-resolved result item only highlights the matching slot here -
        // the recipe list itself is fixed to "matches" - and mirrors what JEI does for bookmarks.
        List<IFocus<?>> focuses = new ArrayList<>(1);
        if (focusStack != null && !focusStack.isEmpty()) {
            focuses.add(runtime.getJeiHelpers().getFocusFactory()
                    .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, focusStack));
        }
        runtime.getRecipesGui().showRecipes(category, matches, focuses);
        return true;
    }

    /** {@code getRegistryName} is a third-party override on modded categories - never let it break the scan. */
    private static <T> ResourceLocation registryNameOrNull(IRecipeCategory<T> category, T recipe) {
        try {
            return category.getRegistryName(recipe);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private ResearchLibJeiRuntime() {
    }
}
