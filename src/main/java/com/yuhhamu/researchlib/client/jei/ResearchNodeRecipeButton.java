package com.yuhhamu.researchlib.client.jei;

import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import com.yuhhamu.researchlib.registry.ModItems;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.buttons.IButtonState;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * §65 (2026-09-08, user request: 「"レシピをブックマークに追加"の上に、"関連するノードを表示"ボタンを作成して
 * ください」): adds a ResearchLib button to the vertical button column JEI draws beside a recipe in its
 * recipe screen - the column whose existing entries are "+ (recipe transfer)" and "レシピをブックマークに
 * 追加". Clicking it opens the research tree focused on the node that would unlock this recipe
 * ({@link ResearchTreeFocusLink}, the same destination as §63's "ロック中" badge).
 *
 * <p><b>This uses JEI's official public API, not a Mixin.</b> Verified with {@code javap} against the
 * real {@code jei-1.20.1-forge-15.48.0.179} jar plus its sources jar (2026-09-08):</p>
 * <pre>
 * public interface mezz.jei.api.registration.IAdvancedRegistration {
 *   public default void addRecipeButtonFactory(mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory);  // @since 15.38.0
 * }
 * public interface mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory {
 *   public abstract &lt;T&gt; mezz.jei.api.gui.buttons.IIconButtonController createButtonController(
 *       mezz.jei.api.gui.IRecipeLayoutDrawable&lt;T&gt;);
 * }
 * public interface mezz.jei.api.gui.buttons.IIconButtonController {
 *   public abstract boolean onPress(mezz.jei.api.gui.inputs.IJeiUserInput);
 *   public default void getTooltips(mezz.jei.api.gui.builder.ITooltipBuilder);
 *   public default void initState(mezz.jei.api.gui.buttons.IButtonState);
 *   public default void updateState(mezz.jei.api.gui.buttons.IButtonState);
 *   public default void drawExtras(GuiGraphics, Rect2i, int, int, float);
 * }
 * public interface mezz.jei.api.gui.buttons.IButtonState {
 *   public abstract void setIcon(mezz.jei.api.gui.drawable.IDrawable);
 *   public abstract void setActive(boolean);  public abstract void setVisible(boolean);
 *   public abstract void setForcePressed(boolean);
 * }
 * </pre>
 *
 * <p><b>Why this lands directly above the bookmark button</b> (i.e. exactly where the request asked
 * for it), with no ordering control of our own: {@code mezz.jei.gui.recipes.RecipeLayoutWithButtons}
 * assigns side-button slots in a fixed order - index 0 = recipe transfer, index 1 = bookmark, then
 * every add-on button from index 2 - and {@code IRecipeLayoutDrawable#getSideButtonArea(int)} lays
 * that column out <em>upwards</em> from the transfer button
 * ({@code buttonArea.setY(buttonArea.getY() - yIndex * (height + 2))}, {@code RecipeLayout} in JEI's
 * sources). So index 2 is one slot above the bookmark button. Nothing here can reorder the column;
 * that ordering is JEI's, and it happens to be the one that was asked for.</p>
 *
 * <p><b>§81 (2026-10-31):</b> the button is <em>created</em> for every recipe whose id resolves, and is
 * only <em>visible</em> while the recipe is actually locked ({@link ClientRecipeLockView#isLocked},
 * re-checked from {@link Controller#updateState} on every tick, so finishing the research hides it
 * without a JEI reload). It used to additionally require {@link ClientRecipeLockView#isGated} at
 * layout-creation time, which latched "not gated" for the whole session whenever the layout was built
 * before the sync arrived - the same latch §63 removed from the crafting category extension's
 * predicate. This now mirrors §63's badge exactly.</p>
 */
public final class ResearchNodeRecipeButton implements IRecipeButtonControllerFactory {

    /** JEI's side buttons are 13x13 ({@code RecipeLayout.RECIPE_BUTTON_SIZE}); leave a 1px margin. */
    private static final int ICON_SIZE = 11;

    private final IGuiHelper guiHelper;
    private IDrawable icon;

    ResearchNodeRecipeButton(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
    }

    /**
     * §81 (2026-10-31, レビュー「サイドボタンが「レイアウト生成時の isGated」でラッチする」):
     * このファクトリはレシピレイアウト生成時に1度しか呼ばれないので、ここで {@code isGated}/
     * {@code blockingNodeFor} を見て {@code null} を返すと、データが届く前（ダーク専用サーバーでは
     * {@code TreeSyncPacket} 到着前）に一度判定されれば、そのセッション中ボタンが出ないままになる。
     * プラグイン側は同じラッチ問題を理由にカテゴリ拡張の述語から {@code isGated} を外している
     * ({@code ResearchLibJeiPlugin#registerVanillaCategoryExtensions} の javadoc) ので、ボタン側もそれに合わせる:
     * コントローラは常に作り、表示/非表示の判定は毎 tick 呼ばれる {@code updateState} に寄せる。
     * コントローラはレイアウトあたり1つの record なので、常に作ってもコストは無視できる。
     */
    @Override
    public <T> IIconButtonController createButtonController(IRecipeLayoutDrawable<T> recipeLayoutDrawable) {
        // §73.15: brewing recipes have no registry name to key off (IJeiBrewingRecipe is JEI's own
        // synthesized type, not a Recipe<?>), so they are resolved through the brewing lock view
        // instead. Checked first because getRegistryName would simply return null for them.
        if (recipeLayoutDrawable.getRecipe() instanceof IJeiBrewingRecipe brewingRecipe) {
            return new BrewingController(brewingRecipe, icon());
        }
        ResourceLocation recipeId;
        try {
            recipeId = recipeLayoutDrawable.getRecipeCategory().getRegistryName(recipeLayoutDrawable.getRecipe());
        } catch (RuntimeException e) {
            // getRegistryName is a third-party override on modded categories - a broken one must not
            // take down JEI's whole recipe screen, it just means "no ResearchLib button here".
            return null;
        }
        if (recipeId == null) {
            // §81: これだけはラッチでない（レシピIDが後から生えることはない）ので引き続きここで切る。
            return null;
        }
        return new Controller(recipeId, icon());
    }

    /** Built lazily (and once): the first recipe layout is created well after item models are loaded. */
    private IDrawable icon() {
        if (icon == null) {
            icon = new ScaledIcon(guiHelper.createDrawableItemLike(ModItems.PRIMITIVE_SCIENCE_PACK.get()), ICON_SIZE);
        }
        return icon;
    }

    /** One button, bound to one recipe layout (JEI creates a controller per layout). */
    private record Controller(ResourceLocation recipeId, IDrawable icon) implements IIconButtonController {

        @Override
        public void initState(IButtonState state) {
            state.setIcon(icon);
            updateState(state);
        }

        @Override
        public void updateState(IButtonState state) {
            state.setVisible(ClientRecipeLockView.isLocked(recipeId));
        }

        @Override
        public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.add(Component.translatable("research_lib.jei.show_node"));
            String nodeTitle = ClientRecipeLockView.blockingNodeTitle(recipeId);
            if (nodeTitle != null) {
                tooltip.add(Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                        .withStyle(ChatFormatting.YELLOW));
            }
        }

        @Override
        public boolean onPress(IJeiUserInput input) {
            if (!ClientRecipeLockView.isLocked(recipeId)) {
                return false;
            }
            // isSimulate() is JEI's "could you handle this click?" pass on mouse-down; only the real
            // (mouse-up) pass may change the screen.
            if (!input.isSimulate()) {
                ResearchTreeFocusLink.openForRecipe(recipeId);
            }
            return true;
        }
    }

    /**
     * §73.15: the brewing flavour of {@link Controller}. Same behaviour, different key - the lock
     * state and the target node come from {@link LockedBrewingCategoryDecorator}'s scan over the
     * card's (ingredient, base potion) pairs rather than from a recipe id.
     */
    private record BrewingController(IJeiBrewingRecipe recipe, IDrawable icon) implements IIconButtonController {

        @Override
        public void initState(IButtonState state) {
            state.setIcon(icon);
            updateState(state);
        }

        @Override
        public void updateState(IButtonState state) {
            state.setVisible(LockedBrewingCategoryDecorator.isLocked(recipe));
        }

        @Override
        public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.add(Component.translatable("research_lib.jei.show_node"));
            String nodeTitle = LockedBrewingCategoryDecorator.blockingNodeTitle(recipe);
            if (nodeTitle != null) {
                tooltip.add(Component.translatable("research_lib.jei.unlocked_by", Component.translatable(nodeTitle))
                        .withStyle(ChatFormatting.YELLOW));
            }
        }

        @Override
        public boolean onPress(IJeiUserInput input) {
            ResourceLocation nodeId = LockedBrewingCategoryDecorator.blockingNodeFor(recipe);
            if (nodeId == null) {
                return false;
            }
            if (!input.isSimulate()) {
                ResearchTreeFocusLink.openForNode(nodeId);
            }
            return true;
        }
    }

    /**
     * A 16x16 item drawable squeezed into {@link #ICON_SIZE}. {@code InternalIconButton} centres the
     * icon using {@code getWidth()}/{@code getHeight()}, so a raw item drawable would spill over the
     * 13px button frame on all four sides.
     */
    private record ScaledIcon(IDrawable delegate, int size) implements IDrawable {

        @Override
        public int getWidth() {
            return size;
        }

        @Override
        public int getHeight() {
            return size;
        }

        @Override
        public void draw(GuiGraphics guiGraphics, int xOffset, int yOffset) {
            float scale = size / (float) Math.max(1, delegate.getWidth());
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(xOffset, yOffset, 0);
            guiGraphics.pose().scale(scale, scale, 1.0F);
            delegate.draw(guiGraphics, 0, 0);
            guiGraphics.pose().popPose();
        }
    }
}
