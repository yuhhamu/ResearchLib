package com.yuhhamu.researchlib.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * §50 (2026-08-27, user request: "解放されるもの"欄のレシピ行にも§41のレシピロック合成アイコンを適用
 * したいので汎用化してほしい): the shared "recipe lock" composite icon - one recipe drawn as a single
 * square icon, with a representative-material badge in the bottom-left corner and (for a machine
 * recipe) the recipe's result item in the bottom-right corner. Moved out of {@code
 * ResearchNodeEditorScreen#drawRecipeLockIcon} (§41, where this technique - and the {@link
 * #RECIPE_TYPE_MACHINE_ICONS} processing-machine lookup table - first shipped as a screen-private
 * method) into this standalone, screen-agnostic utility so {@code ResearchNodeEditorScreen}'s
 * recipe-lock cards, {@code ResearchTreeScreen}'s detail-panel "解放されるもの" section, and its
 * mouse-following tooltip's own unlock rows all draw the exact same pixels for "a recipe, as one
 * icon" instead of three independently-maintained near-duplicates.
 *
 * <p>Two responsibilities are kept deliberately separate so a caller can use either independently:
 * {@link #resolveIcons} turns a {@link Recipe} into the {@link Resolved} icon layers to draw
 * (including the {@link #RECIPE_TYPE_MACHINE_ICONS} machine-icon lookup and every fallback §41
 * already established - unresolved/exception-throwing result items, a recipe type with no single
 * "the" machine item, a recipe that fails to resolve at all); {@link #draw} only draws three
 * already-resolved stacks inside a given square, with no recipe-specific knowledge at all.</p>
 *
 * <p><b>§57 (2026-09-08, plan A-2 "機械アイコンの条件付き表示")</b>: a plain {@code minecraft:crafting}
 * recipe no longer draws a crafting-table machine icon at all. Practically every recipe this mod
 * locks is ordinary crafting, so that centered crafting table carried near-zero information while
 * being the noisiest possible background (a 3D block model behind two flat badges). For a crafting
 * recipe the <i>result item</i> becomes the main icon and the bottom-right corner is left empty (the
 * result must never be drawn twice); only a genuinely non-crafting recipe type - furnace / blast
 * furnace / smoker / campfire / stonecutter / smithing table, i.e. the remaining {@link
 * #RECIPE_TYPE_MACHINE_ICONS} entries - keeps §41's original three-layer "machine centered, result
 * bottom-right" arrangement, where the machine really is the information the reader needs. An
 * unlisted (modded) recipe type falls back to the same "result as main icon, no bottom-right corner"
 * shape as crafting, which also fixes a latent §41/§50 defect: the fallback used to put the result
 * item in the main icon <i>and</i> the bottom-right corner simultaneously, drawing the same item
 * twice on top of itself. The bottom-left representative-material badge is common to every case.</p>
 *
 * <p><b>Size ratio</b>: within a {@code cellSize}x{@code cellSize} square, the main icon occupies the
 * full {@code cellSize} (§54), and each corner icon occupies exactly half of the main icon's size
 * (§55, 2026-09-08 user request "1:2にしてください") - i.e. corner : main : corner is exactly 1:2:1
 * by construction ({@code subSize = round(mainSize / 2)}), not just approximately. §57 (plan B-1
 * "セル拡大による等倍描画") pairs this with a 32px cell at {@code ResearchTreeScreen}'s call sites,
 * which lands the corner badges on exactly 16px - vanilla's native item-render size - so they go
 * through {@link #drawScaled}'s unscaled path and stop being resampled at all.</p>
 */
public final class CompositeRecipeIcon {

    private CompositeRecipeIcon() {
    }

    /** §56: pose depth the centered main icon is drawn at (the flat value every layer shared before
     * §56). */
    private static final int MAIN_LAYER_Z = 100;

    /** §56: pose depth both corner icons are drawn at - far enough in front of {@link #MAIN_LAYER_Z}
     * that a block-model main icon's own geometry can never win the depth test against them. */
    private static final int CORNER_LAYER_Z = 300;

    /** §57: the vanilla shaped/shapeless crafting {@link net.minecraft.world.item.crafting.RecipeType}
     * id - the one entry of {@link #RECIPE_TYPE_MACHINE_ICONS} that {@link #resolveIcons}
     * deliberately does <i>not</i> render as a machine icon (see the class javadoc). Kept in the map
     * anyway so the map still documents the complete recipe-type -&gt; machine mapping and so callers
     * that want "which machine is this recipe made in" (rather than "how do I draw it") keep getting
     * an answer for crafting too. */
    private static final ResourceLocation CRAFTING_TYPE_ID = new ResourceLocation("minecraft", "crafting");

    /** RecipeType id -&gt; "processing machine" item id, moved verbatim from §41's {@code
     * ResearchNodeEditorScreen#RECIPE_TYPE_MACHINE_ICONS}. A recipe type not listed here (a modded
     * machine recipe - AE2/Mekanism/etc. have no single universal "the" machine item, e.g. AE2 has
     * several crafting-related blocks and Mekanism has a different machine per recipe type) is left
     * unresolved by design; {@link #resolveIcons} falls back to the recipe's own result item as the
     * main icon in that case instead of guessing a wrong machine. */
    public static final Map<ResourceLocation, ResourceLocation> RECIPE_TYPE_MACHINE_ICONS = Map.ofEntries(
            Map.entry(CRAFTING_TYPE_ID, new ResourceLocation("minecraft", "crafting_table")),
            Map.entry(new ResourceLocation("minecraft", "smelting"), new ResourceLocation("minecraft", "furnace")),
            Map.entry(new ResourceLocation("minecraft", "blasting"), new ResourceLocation("minecraft", "blast_furnace")),
            Map.entry(new ResourceLocation("minecraft", "smoking"), new ResourceLocation("minecraft", "smoker")),
            Map.entry(new ResourceLocation("minecraft", "campfire_cooking"), new ResourceLocation("minecraft", "campfire")),
            Map.entry(new ResourceLocation("minecraft", "stonecutting"), new ResourceLocation("minecraft", "stonecutter")),
            Map.entry(new ResourceLocation("minecraft", "smithing"), new ResourceLocation("minecraft", "smithing_table"))
    );

    /**
     * The resolved icon layers a {@link #draw} call needs. Any layer may be {@link ItemStack#EMPTY}
     * (draw simply skips an empty layer, drawing nothing for it).
     *
     * <p>§57: {@code resultIcon} always carries the recipe's real result item even when it is not
     * drawn in the bottom-right corner (a crafting/unknown-type recipe, where it <i>is</i> the main
     * icon) - {@code ResearchTreeScreen#resolveRecipeRow} reads it for the row's display name, its
     * small-icon fallback and its JEI-jump hitbox, so blanking it here would have silently broken
     * all three. {@code resultDrawnInCorner} is the flag that decides drawing; {@link
     * #resultCornerIcon()} applies it, and the {@link #draw(GuiGraphics, int, int, int, Resolved)}
     * overload below is the call every screen should use so the rule can never be forgotten at a
     * call site.</p>
     */
    public record Resolved(ItemStack mainIcon, ItemStack materialIcon, ItemStack resultIcon, boolean resultDrawnInCorner) {

        /** Convenience for callers that build a {@code Resolved} by hand rather than via {@link
         * #resolveIcons} (e.g. the editor's "no client level yet" crafting-table-only placeholder) -
         * keeps §50's original 3-arg shape working, with the pre-§57 "the result belongs in the
         * corner" default. */
        public Resolved(ItemStack mainIcon, ItemStack materialIcon, ItemStack resultIcon) {
            this(mainIcon, materialIcon, resultIcon, true);
        }

        /** The stack to draw in the bottom-right corner: the result item for a machine recipe, or
         * nothing when the result is already the main icon (§57). */
        public ItemStack resultCornerIcon() {
            return resultDrawnInCorner ? resultIcon : ItemStack.EMPTY;
        }
    }

    /**
     * Resolves {@code recipe} into the {@link Resolved} icon layers, reusing every fallback rule §41
     * established: the result item can throw for a handful of special recipe types (armor dye,
     * firework star, ...) when asked for a result outside an actual crafting context - caught and
     * treated as empty; the representative material is the first non-empty {@link Ingredient}'s own
     * first concrete item (a tag-backed ingredient's first member, same "pick one representative
     * item" simplification this project already uses elsewhere). {@code recipe == null} (a
     * stale/unresolved recipe id) short-circuits straight to a last-resort crafting-table-only icon.
     *
     * <p>§57 (plan A-2): the main icon is now the {@link #RECIPE_TYPE_MACHINE_ICONS} machine
     * <i>only</i> for a non-{@link #CRAFTING_TYPE_ID} recipe type; a crafting recipe, and any recipe
     * type absent from the map, uses the result item as the main icon and suppresses the
     * bottom-right corner entirely. See the class javadoc for the reasoning.</p>
     */
    public static Resolved resolveIcons(Recipe<?> recipe, RegistryAccess registryAccess) {
        if (recipe == null) {
            return new Resolved(new ItemStack(Items.CRAFTING_TABLE), ItemStack.EMPTY, ItemStack.EMPTY, false);
        }
        ItemStack resultIcon = ItemStack.EMPTY;
        try {
            resultIcon = recipe.getResultItem(registryAccess).copy();
        } catch (RuntimeException ignored) {
            // See javadoc above - mirrors ResearchNodeEditorScreen#findRecipesForResultItem's own
            // handling of the same special-case recipes.
        }
        ItemStack materialIcon = ItemStack.EMPTY;
        for (ItemStack candidate : ingredientIcons(recipe)) {
            materialIcon = candidate;
            break;
        }
        ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        ResourceLocation machineId = typeId != null && !CRAFTING_TYPE_ID.equals(typeId)
                ? RECIPE_TYPE_MACHINE_ICONS.get(typeId)
                : null;
        if (machineId != null) {
            // A real machine recipe (furnace/blast furnace/smoker/campfire/stonecutter/smithing
            // table): §41's original three layers, where the machine is the point of the icon.
            Item machineItem = BuiltInRegistries.ITEM.getOptional(machineId).orElse(Items.CRAFTING_TABLE);
            return new Resolved(new ItemStack(machineItem), materialIcon, resultIcon, true);
        }
        // Plain crafting, or an unlisted (modded) recipe type: the finished item is the icon, and the
        // bottom-right corner stays empty so it is never drawn twice (§57).
        ItemStack mainIcon = resultIcon.isEmpty() ? new ItemStack(Items.CRAFTING_TABLE) : resultIcon.copy();
        return new Resolved(mainIcon, materialIcon, resultIcon, false);
    }

    /** One representative {@link ItemStack} per non-empty {@link Recipe#getIngredients()} slot (the
     * ingredient's own first concrete item), moved verbatim from §40/§41's {@code
     * ResearchNodeEditorScreen#recipeIngredientIcons} - kept public since {@code
     * ResearchNodeEditorScreen}'s recipe-lock candidate dropdown still needs the *whole* ingredient
     * list (not just the first one {@link #resolveIcons} picks) for its own ingredient-icon row. */
    public static List<ItemStack> ingredientIcons(Recipe<?> recipe) {
        List<ItemStack> icons = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            ItemStack[] items = ingredient.getItems();
            if (items.length > 0) {
                icons.add(items[0]);
            }
        }
        return icons;
    }

    /** §57: the call every screen should use - applies {@link Resolved#resultCornerIcon()} so the
     * "a crafting recipe's result is the main icon, not a corner badge" rule (plan A-2) can never be
     * forgotten at an individual call site. */
    public static void draw(GuiGraphics graphics, int x, int y, int cellSize, Resolved resolved) {
        draw(graphics, x, y, cellSize, resolved.mainIcon(), resolved.materialIcon(), resolved.resultCornerIcon());
    }

    /**
     * Draws the composite icon inside the {@code cellSize}x{@code cellSize} square whose top-left
     * corner is {@code (x, y)}: {@code mainIcon} at the full {@code cellSize} (§54), {@code
     * materialIcon} in the bottom-left corner and {@code resultIcon} in the bottom-right corner, each
     * at exactly half of the main icon's size (corner:main:corner = 1:2:1 by construction, §55). Any
     * {@code ItemStack.EMPTY} layer is simply skipped (drawn as nothing), which is how §57's
     * crafting-recipe case gets its empty bottom-right corner and how a recipe with no resolvable
     * ingredient gets no bottom-left badge.
     *
     * <p>§57 (plan B-1): at the 32px cell {@code ResearchTreeScreen} now uses, {@code subSize}
     * evaluates to exactly 16 - vanilla's native item-render size - so both corner badges take
     * {@link #drawScaled}'s unscaled path and are drawn 1:1 with no resampling blur at all. That
     * exact-16 landing is the whole reason the cell grew to 32 rather than some intermediate size.</p>
     */
    public static void draw(GuiGraphics graphics, int x, int y, int cellSize, ItemStack mainIcon, ItemStack materialIcon, ItemStack resultIcon) {
        int mainSize = Math.max(1, cellSize);
        int subSize = Math.max(1, Math.round(mainSize / 2f));
        int mainX = x + (cellSize - mainSize) / 2;
        int mainY = y + (cellSize - mainSize) / 2;
        drawScaled(graphics, mainIcon, mainX, mainY, mainSize, MAIN_LAYER_Z);
        drawScaled(graphics, materialIcon, x, y + cellSize - subSize, subSize, CORNER_LAYER_Z);
        drawScaled(graphics, resultIcon, x + cellSize - subSize, y + cellSize - subSize, subSize, CORNER_LAYER_Z);
    }

    /** Renders {@code stack} as a {@code size}x{@code size} square at {@code (x, y)}, at pose depth
     * {@code z} - vanilla item rendering is native-16px, so every layer goes through the same pose
     * push/translate/scale/pop technique §40/§41 already established ({@code RegistrySearchField}'s
     * ingredient-icon row, {@code ResearchTreeScreen#drawUnlockRow}/{@code #drawTooltipUnlockRow}).
     * A {@code size} of exactly 16 skips the scale entirely and is therefore pixel-exact - see
     * {@link #draw}'s §57 note on why the 32px cell was chosen to land the corners there.
     *
     * <p>§56 (2026-09-08, user request "中央アイコンと角アイコンのレイヤーを調整し、角アイコンが必ず
     * 手前になるようにしてください"): {@code z} is a parameter rather than the flat {@code 100} every
     * layer used to share. Item models are rendered as real 3D geometry with depth testing, so two
     * overlapping items at the *same* pose depth resolve against each other per-fragment by their own
     * model geometry - a thick/tall main icon (a block model such as a furnace, which extends toward
     * the viewer far more than a flat item sprite) could therefore win the depth test over a corner
     * icon drawn later and partially hide it, which is exactly the artefact that request was about.
     * Separating the layers by {@link #CORNER_LAYER_Z} - {@link #MAIN_LAYER_Z} (=200, comfortably
     * more than any vanilla item model's own depth) makes the corner icons win unconditionally,
     * independent of draw order or model shape. Note the {@code size == 16} early-return fast path
     * was dropped in §56: it bypassed the pose translate entirely and so could not carry a depth. The
     * {@code size != 16} guard that remains only skips the (identity) scale, not the translate.</p> */
    private static void drawScaled(GuiGraphics graphics, ItemStack stack, int x, int y, int size, int z) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, z);
        if (size != 16) {
            graphics.pose().scale((float) size / 16f, (float) size / 16f, 1f);
        }
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popPose();
    }
}
