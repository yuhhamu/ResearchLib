package com.yuhhamu.researchlib.client.edit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.client.ui.GuiText;
import com.yuhhamu.researchlib.client.ui.IconGridCell;
import com.yuhhamu.researchlib.client.ui.RecipeTypeMachines;
import com.yuhhamu.researchlib.core.data.ResearchLevels;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.network.TreeSyncPacket;
import com.yuhhamu.researchlib.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.yuhhamu.researchlib.client.ui.EyedropperButton;
import com.yuhhamu.researchlib.client.ui.FlatButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * §87 (2026-12-03, ユーザー要望「ノードの作成画面をグラフィカルなものにしてください」, 形は「カード+タブ」を選択):
 * the settings popup for one research node.
 *
 * <ul>
 *   <li><b>Card preview</b> on top - the node exactly as the tree draws it ({@link IconGridCell}, the
 *       same pack strip), its name, its time and its id. It follows every edit live.</li>
 *   <li><b>Five icon tabs</b> - 基本 / コスト / 前提 / 解放 / 配置 - each a short page instead of the
 *       §82 single 17-row list.</li>
 *   <li><b>Things are slots, not text.</b> Science packs are a row of toggle slots (every pack there
 *       is, lit when required); prerequisites and the unlocked items/blocks/recipes are slot grids
 *       with a "+" slot that opens the {@link ListPickerScreen}, and a right click takes one out.
 *       Numbers have -/+ buttons (Shift = x10).</li>
 * </ul>
 *
 * <p>Unchanged from §82: OK writes the whole node back through {@link EditSession#submit}, Cancel/Esc
 * drops every change, and the popup works on a deep copy of the node's JSON so every field it has no
 * widget for goes back out untouched.</p>
 */
public final class NodeConfigScreen extends EditChildScreen {

    private static final TagKey<Item> SCIENCE_PACK_TAG =
            TagKey.create(Registries.ITEM, new ResourceLocation("research_lib", "science_packs"));
    private static final int POSITION_LIMIT = ResearchNode.LayoutPosition.LIMIT;
    private static final int SORT_HINT_LIMIT = 1_000_000;
    private static final int MAX_SECONDS = ResearchLevels.MAX_SCALED_TICKS / 20;

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 232;
    private static final int LABEL_WIDTH = 72;
    private static final int ROW_HEIGHT = 20;
    private static final int WIDGET_HEIGHT = 16;
    private static final int SLOT = 18;
    private static final int CARD_TOP = 6;
    private static final int TABS_TOP = 44;
    private static final int TAB_HEIGHT = 20;
    private static final int CONTENT_TOP = 70;

    private static final int COLOR_PANEL = 0xFF2B2B2B;
    private static final int COLOR_TAB = 0xFF1E1E1E;
    private static final int COLOR_SLOT = 0xFF161616;
    private static final int COLOR_SLOT_EDGE = 0xFF555555;
    private static final int COLOR_ON = 0xFF55CC55;

    private enum Tab {
        BASIC("basic"), COST("cost"), PREREQ("prereq"), UNLOCK("unlock"), LAYOUT("layout");

        final String key;

        Tab(String key) {
            this.key = key;
        }
    }

    /** One square slot drawn by this screen (not a vanilla widget): an item, a "+" or a "+N". */
    private record GridSlot(int x, int y, int w, ItemStack icon, String text, List<Component> tooltip,
                            boolean on, boolean dim, Runnable left, Runnable right) {
    }

    /** §88/§89: one {@code research_lib:brewing} lock - ingredient item, optional base / result potion. Shown in the recipe row. */
    private record Brewing(String ingredient, String basePotion, String resultPotion) {
    }

    /** §88: the five Tier1 action ids (§14.4); everything else comes from the nodes or is typed in. */
    private static final List<String> BUILTIN_ACTIONS = List.of(
            "research_lib:nether_portal_creation", "research_lib:animal_breeding", "research_lib:crop_planting",
            "research_lib:crop_harvest", "research_lib:bonemeal_use");
    private static final String ANY = "*";

    private record Label(int x, int y, Component text) {
    }

    private final ResourceLocation nodeId;
    private final JsonObject node;
    private final JsonObject original;
    private final int[] currentSlot;

    // ---- working state (survives a resize / a tab switch / a picker round-trip) ----
    private String title;
    private String description;
    private String sortText;
    private String tagsText;
    private String secondsText;
    private String timesText;
    private String posXText;
    private String posYText;
    private String icon;
    private String category;
    private boolean silent;
    private boolean posAuto;
    private final List<String> prerequisites = new ArrayList<>();
    private final List<String> packs = new ArrayList<>();
    private final List<String> elementItems = new ArrayList<>();
    private final List<String> elementBlocks = new ArrayList<>();
    private final Map<String, JsonArray> elementItemKinds = new HashMap<>();
    private final Map<String, JsonArray> elementBlockKinds = new HashMap<>();
    private final List<String> recipeLocks = new ArrayList<>();
    private final List<String> actionLocks = new ArrayList<>();
    private final List<Brewing> brewingLocks = new ArrayList<>();
    private final List<String> recipeTypeLocks = new ArrayList<>();
    private boolean elementHideFromJei;
    /**
     * §95: names of the {@code research_lib:fire_event} unlock effects this screen owns - one per name,
     * written as {@code {"type":"research_lib:fire_event","data":{"event":"<name>"}}}. A KubeJS server
     * script listens with {@code ResearchLibEvents.fireEvent('<name>', event => { ... })}. Comma separated.
     */
    private String scriptEventsText = "";
    private Tab tab = Tab.BASIC;
    /** §88: tag suggestions currently shown under/over the tag box, and the highlighted one. */
    private List<String> tagSuggestions = List.of();
    private int tagSuggestionIndex;
    private Set<String> knownTags;

    // ---- widgets of the current tab, rebuilt by init() (null when not on screen) ----
    private EditBox titleBox;
    private EditBox descriptionBox;
    private EditBox sortBox;
    private EditBox tagsBox;
    private EditBox secondsBox;
    private EditBox timesBox;
    private EditBox posXBox;
    private EditBox posYBox;
    private EditBox scriptEventsBox;
    private final List<GridSlot> gridSlots = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();

    private int panelX;
    private int panelY;

    /**
     * @param currentSlot where the node sits on the canvas right now ({@code [x, y]} in slot units) - the
     *                    starting values of the position fields when the node has no explicit position.
     */
    public NodeConfigScreen(Screen parent, ResourceLocation nodeId, int[] currentSlot) {
        super(Component.translatable("gui.research_lib.edit.config_title"), parent);
        this.nodeId = nodeId;
        this.original = EditSession.copyOf(nodeId);
        this.node = original == null ? new JsonObject() : original.deepCopy();
        this.currentSlot = currentSlot;
        load();
    }

    // ------------------------------------------------------------------ JSON <-> state

    private void load() {
        JsonObject display = displayOf(node);
        title = str(display, "title", "");
        description = str(display, "description", "");
        icon = str(display, "icon", "minecraft:book");
        category = str(display, "category", EditSession.categories().isEmpty()
                ? "research_lib:main" : EditSession.categories().get(0).toString());
        sortText = display.has("sort_hint") ? display.get("sort_hint").getAsString() : "0";
        silent = display.has("silent") && display.get("silent").getAsBoolean();

        tagsText = String.join(", ", strings(node, "tags"));
        prerequisites.addAll(strings(node, "prerequisites"));

        int seconds = 10;
        int times = 1;
        if (node.has("science_pack_cost") && node.get("science_pack_cost").isJsonObject()) {
            JsonObject sc = node.getAsJsonObject("science_pack_cost");
            packs.addAll(strings(sc, "packs"));
            if (sc.has("processing_ticks")) {
                seconds = Math.max(1, sc.get("processing_ticks").getAsInt() / 20);
            }
            if (sc.has("times")) {
                times = Math.max(1, sc.get("times").getAsInt());
            }
        }
        secondsText = Integer.toString(seconds);
        timesText = Integer.toString(times);

        if (node.has("locks") && node.get("locks").isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray("locks")) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject lock = el.getAsJsonObject();
                String type = str(lock, "type", "");
                if (type.equals("research_lib:recipe") && lock.has("recipes")) {
                    recipeLocks.addAll(strings(lock, "recipes"));
                } else if (type.equals("research_lib:element")) {
                    elementItems.addAll(strings(lock, "items"));
                    elementBlocks.addAll(strings(lock, "blocks"));
                    keepKinds(lock, "items", "item", elementItems, elementItemKinds);
                    keepKinds(lock, "blocks", "block", elementBlocks, elementBlockKinds);
                    elementHideFromJei |= lock.has("hide_from_jei") && lock.get("hide_from_jei").getAsBoolean();
                } else if (type.equals("research_lib:action") && lock.has("action")) {
                    actionLocks.add(str(lock, "action", ""));
                } else if (type.equals("research_lib:brewing") && lock.has("ingredient")) {
                    brewingLocks.add(new Brewing(str(lock, "ingredient", ""),
                            str(lock, "base_potion", null), str(lock, "result_potion", null)));
                } else if (type.equals("research_lib:recipe_type") && lock.has("recipe_types")) {
                    recipeTypeLocks.addAll(strings(lock, "recipe_types"));
                }
            }
        }
        List<String> scriptEvents = new ArrayList<>();
        if (node.has("unlocks") && node.get("unlocks").isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray("unlocks")) {
                String name = scriptEventName(el);
                if (name != null) {
                    scriptEvents.add(name);
                }
            }
        }

        scriptEventsText = String.join(", ", scriptEvents);

        posAuto = !(node.has("position") && node.get("position").isJsonObject());
        int px = currentSlot != null ? currentSlot[0] : 0;
        int py = currentSlot != null ? currentSlot[1] : 0;
        if (!posAuto) {
            JsonObject pos = node.getAsJsonObject("position");
            px = pos.has("x") ? pos.get("x").getAsInt() : px;
            py = pos.has("y") ? pos.get("y").getAsInt() : py;
        }
        posXText = Integer.toString(px);
        posYText = Integer.toString(py);
    }

    private void commit() {
        syncBoxes();
        JsonObject display = displayOf(node);
        display.addProperty("title", title.isBlank() ? nodeId.getPath() : title);
        if (description.isEmpty()) {
            display.remove("description");
        } else {
            display.addProperty("description", description);
        }
        display.addProperty("icon", icon);
        display.addProperty("category", category);
        int sortHint = clampInt(sortText, 0, -SORT_HINT_LIMIT, SORT_HINT_LIMIT);
        if (sortHint == 0) {
            display.remove("sort_hint");
        } else {
            display.addProperty("sort_hint", sortHint);
        }
        if (silent) {
            display.addProperty("silent", true);
        } else {
            display.remove("silent");
        }

        JsonArray tagArray = new JsonArray();
        for (String raw : tagsText.split(",")) {
            String tag = raw.trim();
            if (!tag.isEmpty()) {
                tagArray.add(tag);
            }
        }
        putOrRemove(node, "tags", tagArray);
        putOrRemove(node, "prerequisites", toArray(prerequisites));

        if (packs.isEmpty()) {
            node.remove("science_pack_cost");
        } else {
            JsonObject sc = new JsonObject();
            sc.add("packs", toArray(packs));
            sc.addProperty("processing_ticks", clampInt(secondsText, 10, 1, MAX_SECONDS) * 20);
            sc.addProperty("times", clampInt(timesText, 1, 1, ResearchLevels.MAX_SCALED_TIMES));
            node.add("science_pack_cost", sc);
        }

        // Locks this screen does not own (a recipe_lock_group lock, another mod's lock type) pass through.
        JsonArray originalLocks = node.has("locks") && node.get("locks").isJsonArray()
                ? node.getAsJsonArray("locks") : new JsonArray();
        JsonArray locks = new JsonArray();
        for (JsonElement el : originalLocks) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject lock = el.getAsJsonObject();
            String type = str(lock, "type", "");
            boolean owned = (type.equals("research_lib:recipe") && lock.has("recipes"))
                    || type.equals("research_lib:element")
                    || (type.equals("research_lib:action") && lock.has("action"))
                    || (type.equals("research_lib:brewing") && lock.has("ingredient"))
                    || (type.equals("research_lib:recipe_type") && lock.has("recipe_types"));
            if (!owned) {
                locks.add(lock);
            }
        }
        if (!recipeLocks.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", "research_lib:recipe");
            lock.add("recipes", toArray(recipeLocks));
            locks.add(lock);
        }
        if (!elementItems.isEmpty() || !elementBlocks.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", "research_lib:element");
            if (!elementItems.isEmpty()) {
                lock.add("items", withKinds(elementItems, "item", elementItemKinds));
            }
            if (!elementBlocks.isEmpty()) {
                lock.add("blocks", withKinds(elementBlocks, "block", elementBlockKinds));
            }
            if (elementHideFromJei) {
                lock.addProperty("hide_from_jei", true);
            }
            locks.add(lock);
        }
        if (!recipeTypeLocks.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", "research_lib:recipe_type");
            lock.add("recipe_types", toArray(recipeTypeLocks));
            locks.add(lock);
        }
        for (String action : actionLocks) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", "research_lib:action");
            lock.addProperty("action", action);
            locks.add(lock);
        }
        for (Brewing brewing : brewingLocks) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", "research_lib:brewing");
            lock.addProperty("ingredient", brewing.ingredient());
            if (brewing.basePotion() != null) {
                lock.addProperty("base_potion", brewing.basePotion());
            }
            if (brewing.resultPotion() != null) {
                lock.addProperty("result_potion", brewing.resultPotion());
            }
            locks.add(lock);
        }
        // §88: the same set of locks in a different order is not an edit - keep the file's order, so an
        // untouched jar-bundled node still compares equal below and is not copied into the datapack.
        if (!sameElements(locks, originalLocks)) {
            putOrRemove(node, "locks", locks);
        }

        // §95: script events. Unlock effects this screen does not own (attribute_bonus, a fire_event with
        // other data, another mod's effect) pass through untouched, like the locks above.
        JsonArray originalUnlocks = node.has("unlocks") && node.get("unlocks").isJsonArray()
                ? node.getAsJsonArray("unlocks") : new JsonArray();
        JsonArray unlocks = new JsonArray();
        for (JsonElement el : originalUnlocks) {
            if (scriptEventName(el) == null) {
                unlocks.add(el);
            }
        }
        Set<String> names = new LinkedHashSet<>();
        for (String raw : scriptEventsText.split(",")) {
            String name = raw.trim();
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        for (String name : names) {
            JsonObject data = new JsonObject();
            data.addProperty("event", name);
            JsonObject effect = new JsonObject();
            effect.addProperty("type", "research_lib:fire_event");
            effect.add("data", data);
            unlocks.add(effect);
        }
        if (!sameElements(unlocks, originalUnlocks)) {
            putOrRemove(node, "unlocks", unlocks);
        }

        if (posAuto) {
            node.remove("position");
        } else {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", clampInt(posXText, 0, -POSITION_LIMIT, POSITION_LIMIT));
            pos.addProperty("y", clampInt(posYText, 0, -POSITION_LIMIT, POSITION_LIMIT));
            node.add("position", pos);
        }

        // An untouched node is not re-saved: that would copy a jar-bundled node into the editor
        // datapack and stop it receiving the mod's own later changes to that node.
        if (!node.equals(original)) {
            EditSession.submit(nodeId, node);
        }
    }

    /** Pulls whatever is typed in the current tab's text boxes into the state fields. */
    private void syncBoxes() {
        if (titleBox != null) {
            title = titleBox.getValue();
        }
        if (descriptionBox != null) {
            description = descriptionBox.getValue();
        }
        if (sortBox != null) {
            sortText = sortBox.getValue();
        }
        if (tagsBox != null) {
            tagsText = tagsBox.getValue();
        }
        if (secondsBox != null) {
            secondsText = secondsBox.getValue();
        }
        if (timesBox != null) {
            timesText = timesBox.getValue();
        }
        if (posXBox != null) {
            posXText = posXBox.getValue();
        }
        if (posYBox != null) {
            posYText = posYBox.getValue();
        }
        if (scriptEventsBox != null) {
            scriptEventsText = scriptEventsBox.getValue();
        }
    }

    // ------------------------------------------------------------------ widgets

    @Override
    protected void init() {
        super.init();
        syncBoxes();
        titleBox = null;
        descriptionBox = null;
        sortBox = null;
        tagsBox = null;
        secondsBox = null;
        timesBox = null;
        posXBox = null;
        posYBox = null;
        scriptEventsBox = null;
        gridSlots.clear();
        labels.clear();

        panelX = (width - PANEL_WIDTH) / 2;
        panelY = Math.max(2, (height - PANEL_HEIGHT) / 2);

        switch (tab) {
            case BASIC -> initBasic();
            case COST -> initCost();
            case PREREQ -> initPrereq();
            case UNLOCK -> initUnlock();
            case LAYOUT -> initLayout();
        }

        int buttonY = panelY + PANEL_HEIGHT - 24;
        addRenderableWidget(new FlatButton(panelX + PANEL_WIDTH - 8 - 130, buttonY, 62, 18, Component.translatable("gui.research_lib.edit.ok"), () -> {
            commit();
            closeToParent();
        }));
        addRenderableWidget(new FlatButton(panelX + PANEL_WIDTH - 8 - 64, buttonY, 62, 18, Component.translatable("gui.research_lib.edit.cancel"), () -> closeToParent()));
    }

    private int rowY(int row) {
        return panelY + CONTENT_TOP + row * ROW_HEIGHT;
    }

    private int valueX() {
        return panelX + 8 + LABEL_WIDTH;
    }

    private int valueWidth() {
        return PANEL_WIDTH - 16 - LABEL_WIDTH;
    }

    private void label(int row, String fieldKey) {
        labels.add(new Label(panelX + 8, rowY(row) + 5, Component.translatable("gui.research_lib.edit.field." + fieldKey)));
    }

    private void initBasic() {
        label(0, "title");
        titleBox = textBox(valueX(), rowY(0), valueWidth(), title, 1024, null);
        label(1, "description");
        descriptionBox = textBox(valueX(), rowY(1), valueWidth(), description, 1024, null);
        label(2, "icon");
        gridSlots.add(new GridSlot(valueX(), rowY(2) - 1, SLOT, stackOf(icon), null,
                List.of(Component.literal(itemName(icon))), false, false, this::openIconPicker, null));
        label(3, "category");
        addRenderableWidget(new FlatButton(valueX(), rowY(3), valueWidth(), WIDGET_HEIGHT,
                Component.literal(category), this::openCategoryPicker));
        label(4, "sort_hint");
        sortBox = stepper(rowY(4), sortText, 8, s -> s.matches("-?\\d{0,7}"), 1, 10, -SORT_HINT_LIMIT, SORT_HINT_LIMIT, true);
        label(5, "silent");
        addRenderableWidget(new FlatButton(valueX(), rowY(5), 48, WIDGET_HEIGHT, Component.translatable(silent ? "gui.research_lib.edit.on" : "gui.research_lib.edit.off"), () -> {
                    silent = !silent;
                    rebuild();
                }));
        label(6, "tags");
        tagsBox = textBox(valueX(), rowY(6), valueWidth(), tagsText, 256, null);
    }

    private void initCost() {
        label(0, "packs");
        // Every pack there is, as a toggle: lit = this research needs it.
        List<String> shown = new ArrayList<>();
        for (String id : availablePacks()) {
            shown.add(id);
        }
        for (String id : packs) {
            if (!shown.contains(id)) {
                shown.add(0, id); // chosen but no longer known: still visible, still removable
            }
        }
        int cols = Math.max(1, valueWidth() / SLOT);
        for (int i = 0; i < shown.size(); i++) {
            String id = shown.get(i);
            boolean on = packs.contains(id);
            int x = valueX() + (i % cols) * SLOT;
            int y = rowY(0) - 1 + (i / cols) * SLOT;
            Runnable toggle = () -> {
                if (!packs.remove(id)) {
                    packs.add(id);
                }
                rebuild();
            };
            gridSlots.add(new GridSlot(x, y, SLOT, packIcon(id), null, List.of(Component.literal(packName(id))),
                    on, !on, toggle, null));
        }
        int packRows = Math.max(1, (shown.size() + cols - 1) / cols);
        int row = packRows <= 1 ? 1 : 2;
        label(row, "seconds");
        secondsBox = stepper(rowY(row), secondsText, 5, s -> s.matches("\\d{0,5}"), 1, 10, 1, MAX_SECONDS, true);
        label(row + 1, "times");
        timesBox = stepper(rowY(row + 1), timesText, 7, s -> s.matches("\\d{0,7}"), 1, 10, 1, ResearchLevels.MAX_SCALED_TIMES, true);
    }

    private void initPrereq() {
        label(0, "prerequisites");
        // §92: pick a prerequisite by clicking it on the tree.
        addRenderableWidget(new EyedropperButton(valueX() - 20, rowY(0), Component.translatable("gui.research_lib.edit.eyedropper"),
                () -> pickOnTree(false)));
        grid(rowY(0) - 1, 6, prerequisites, NodeConfigScreen::nodeIconOf,
                id -> List.of(Component.literal(nodeTitle(id)), Component.literal(id).withStyle(ChatFormatting.DARK_GRAY)),
                this::openPrerequisitePicker);
    }

    private void initUnlock() {
        // §88/§89: one row per kind of lock. Brewing is a recipe (§89: ユーザー要望「醸造はレシピにして
        // ください」), so it shares the recipe row; "machine" is a whole recipe type. A row that
        // overflows ends in "+N", which opens the picker listing all of them.
        label(0, "unlock_items");
        grid(rowY(0) - 1, 1, elementItems, NodeConfigScreen::stackOf,
                id -> List.of(Component.literal(itemName(id))), this::openElementItemPicker);
        label(1, "unlock_blocks");
        grid(rowY(1) - 1, 1, elementBlocks, NodeConfigScreen::blockStackOf,
                id -> List.of(Component.literal(blockName(id))), this::openElementBlockPicker);
        label(2, "unlock_recipes");
        List<String> recipeRow = new ArrayList<>(recipeLocks);
        for (Brewing brewing : brewingLocks) {
            recipeRow.add(brewingId(brewing));
        }
        grid(rowY(2) - 1, 1, recipeRow, NodeConfigScreen::recipeRowIcon, this::recipeRowTooltip, this::openRecipePicker,
                this::removeRecipeRowEntry);
        label(3, "unlock_machines");
        grid(rowY(3) - 1, 1, recipeTypeLocks, NodeConfigScreen::machineIcon,
                id -> List.of(Component.literal(machineName(id)), Component.literal(id).withStyle(ChatFormatting.DARK_GRAY)),
                this::openMachinePicker);
        label(4, "unlock_actions");
        actionChips(rowY(4) - 1);
        // §95: KubeJS listeners for this research (ユーザー指示「Kubejsにリスナーを追加するかたちにしてください」).
        label(5, "script_events");
        scriptEventsBox = textBox(valueX(), rowY(5), valueWidth(), scriptEventsText, 512,
                s -> s.matches("[A-Za-z0-9_:./, -]*"));
        scriptEventsBox.setHint(Component.translatable("gui.research_lib.edit.script_events.hint").withStyle(ChatFormatting.DARK_GRAY));
        scriptEventsBox.setTooltip(Tooltip.create(Component.translatable("gui.research_lib.edit.script_events.tooltip")));
    }

    /**
     * §95: the script event name of an unlock effect this screen owns - a {@code research_lib:fire_event}
     * whose {@code data} is exactly {@code {"event": "<name>"}} - or {@code null} for any other effect.
     */
    private static String scriptEventName(JsonElement el) {
        if (!el.isJsonObject()) {
            return null;
        }
        JsonObject effect = el.getAsJsonObject();
        if (!"research_lib:fire_event".equals(str(effect, "type", "")) || !effect.has("data") || !effect.get("data").isJsonObject()) {
            return null;
        }
        JsonObject data = effect.getAsJsonObject("data");
        if (data.size() != 1 || !data.has("event") || !data.get("event").isJsonPrimitive()) {
            return null;
        }
        String name = data.get("event").getAsString().trim();
        return name.isEmpty() || name.contains(",") ? null : name;
    }

    /** Actions have no item, so they are name chips instead of slots; same left/right-click rules. */
    private void actionChips(int top) {
        int x = valueX();
        int limit = valueX() + valueWidth();
        int plusW = SLOT;
        for (int i = 0; i < actionLocks.size(); i++) {
            String id = actionLocks.get(i);
            String name = actionName(id);
            int w = Math.min(96, font.width(name) + 8);
            int rest = actionLocks.size() - i;
            int reserve = rest > 1 ? font.width("+" + rest) + 8 : plusW;
            if (x + w + 2 + reserve > limit) {
                gridSlots.add(new GridSlot(x, top, font.width("+" + rest) + 8, ItemStack.EMPTY, "+" + rest,
                        List.of(Component.translatable("gui.research_lib.edit.add")), false, false, this::openActionPicker, null));
                return;
            }
            gridSlots.add(new GridSlot(x, top, w, ItemStack.EMPTY, GuiText.truncate(font, name, w - 6),
                    List.of(Component.literal(name), Component.literal(id).withStyle(ChatFormatting.DARK_GRAY),
                            Component.translatable("gui.research_lib.edit.right_click_remove").withStyle(ChatFormatting.GRAY)),
                    false, false, this::openActionPicker, () -> {
                        actionLocks.remove(id);
                        rebuild();
                    }));
            x += w + 2;
        }
        gridSlots.add(new GridSlot(x, top, plusW, ItemStack.EMPTY, "+",
                List.of(Component.translatable("gui.research_lib.edit.add")), false, false, this::openActionPicker, null));
    }

    private void initLayout() {
        label(0, "position");
        // §92: pick the slot by clicking it on the tree (switches the position to manual).
        addRenderableWidget(new EyedropperButton(valueX() - 20, rowY(0), Component.translatable("gui.research_lib.edit.eyedropper"),
                () -> pickOnTree(true)));
        addRenderableWidget(new FlatButton(valueX(), rowY(0), 48, WIDGET_HEIGHT, Component.translatable(posAuto ? "gui.research_lib.edit.auto" : "gui.research_lib.edit.manual"), () -> {
                    syncBoxes();
                    posAuto = !posAuto;
                    rebuild();
                }));
        label(1, "pos_x");
        posXBox = stepper(rowY(1), posXText, 6, s -> s.matches("-?\\d{0,5}"), 1, 5, -POSITION_LIMIT, POSITION_LIMIT, !posAuto);
        label(2, "pos_y");
        posYBox = stepper(rowY(2), posYText, 6, s -> s.matches("-?\\d{0,5}"), 1, 5, -POSITION_LIMIT, POSITION_LIMIT, !posAuto);
    }

    /**
     * A slot grid of {@code ids} with a trailing "+" slot (opens {@code picker}); right click takes an
     * entry out. When the entries do not fit in {@code maxRows}, the last slot becomes "+N" and opens
     * the picker, which shows them all.
     */
    private void grid(int top, int maxRows, List<String> ids, Function<String, ItemStack> iconOf,
                      Function<String, List<Component>> tooltipOf, Runnable picker) {
        grid(top, maxRows, ids, iconOf, tooltipOf, picker, ids::remove);
    }

    private void grid(int top, int maxRows, List<String> ids, Function<String, ItemStack> iconOf,
                      Function<String, List<Component>> tooltipOf, Runnable picker, Consumer<String> remover) {
        int cols = Math.max(1, valueWidth() / SLOT);
        int capacity = cols * maxRows;
        boolean overflow = ids.size() + 1 > capacity;
        int shown = overflow ? capacity - 1 : ids.size();
        for (int i = 0; i < shown; i++) {
            String id = ids.get(i);
            List<Component> tip = new ArrayList<>(tooltipOf.apply(id));
            tip.add(Component.translatable("gui.research_lib.edit.right_click_remove").withStyle(ChatFormatting.GRAY));
            gridSlots.add(new GridSlot(valueX() + (i % cols) * SLOT, top + (i / cols) * SLOT, SLOT, iconOf.apply(id), null,
                    tip, false, false, picker, () -> {
                        remover.accept(id);
                        rebuild();
                    }));
        }
        int last = shown;
        String text = overflow ? "+" + (ids.size() - shown) : "+";
        gridSlots.add(new GridSlot(valueX() + (last % cols) * SLOT, top + (last / cols) * SLOT, SLOT, ItemStack.EMPTY, text,
                List.of(Component.translatable("gui.research_lib.edit.add")), false, false, picker, null));
    }

    private EditBox textBox(int x, int y, int w, String value, int maxLength, Predicate<String> filter) {
        EditBox box = new EditBox(font, x, y, w, WIDGET_HEIGHT, Component.empty());
        box.setMaxLength(maxLength);
        if (filter != null) {
            box.setFilter(filter);
        }
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    /** [-] [ value ] [+] - one step per click, Shift for {@code bigStep}. */
    private EditBox stepper(int y, String value, int maxLength, Predicate<String> filter, int step, int bigStep,
                            int min, int max, boolean enabled) {
        int x = valueX();
        EditBox box = textBox(x + 18, y, 56, value, maxLength, filter);
        box.setEditable(enabled);
        Button minus = new FlatButton(x, y, 16, WIDGET_HEIGHT, Component.literal("-"), () -> nudge(box, -(hasShiftDown() ? bigStep : step), min, max));
        Button plus = new FlatButton(x + 76, y, 16, WIDGET_HEIGHT, Component.literal("+"), () -> nudge(box, hasShiftDown() ? bigStep : step, min, max));
        minus.active = enabled;
        plus.active = enabled;
        addRenderableWidget(minus);
        addRenderableWidget(plus);
        return box;
    }

    private void nudge(EditBox box, int delta, int min, int max) {
        int current = clampInt(box.getValue(), min, min, max);
        box.setValue(Integer.toString(Math.max(min, Math.min(max, current + delta))));
        syncBoxes();
    }

    /**
     * §92: steps aside to the tree for one eyedropper click; this same screen (and its unsaved edits)
     * comes back afterwards. A picked node is added to the prerequisites (once); a picked slot becomes
     * the manual position.
     */
    private void pickOnTree(boolean slot) {
        syncBoxes();
        // The boxes still hold the pre-pick text; init() on return would sync it back over the picked
        // values, so the state fields are the only copy from here on.
        titleBox = null;
        descriptionBox = null;
        sortBox = null;
        tagsBox = null;
        secondsBox = null;
        timesBox = null;
        posXBox = null;
        posYBox = null;
        TreeEditController.PickRequest request = slot
                ? new TreeEditController.PickRequest(nodeId, null, (x, y) -> {
                    posAuto = false;
                    posXText = Integer.toString(x);
                    posYText = Integer.toString(y);
                }, this)
                : new TreeEditController.PickRequest(nodeId, picked -> {
                    String id = picked.toString();
                    if (!prerequisites.contains(id)) {
                        prerequisites.add(id);
                    }
                }, null, this);
        TreeEditController.beginPick(request, parent);
    }

    private void rebuild() {
        syncBoxes();
        rebuildWidgets();
    }

    private void switchTab(Tab next) {
        if (next != tab) {
            syncBoxes();
            tab = next;
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ pickers


    private void openIconPicker() {
        syncBoxes();
        open(Component.translatable("gui.research_lib.edit.field.icon"), itemEntries(), false, List.of(icon),
                chosen -> {
                    if (!chosen.isEmpty()) {
                        icon = chosen.get(0);
                    }
                });
    }

    private void openCategoryPicker() {
        syncBoxes();
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        for (ResourceLocation id : EditSession.categories()) {
            entries.add(new ListPickerScreen.Entry(id.toString(), id.toString(), null));
        }
        open(Component.translatable("gui.research_lib.edit.field.category"), withMissing(entries, List.of(category)),
                false, List.of(category), chosen -> {
                    if (!chosen.isEmpty()) {
                        category = chosen.get(0);
                    }
                });
    }

    private void openPrerequisitePicker() {
        syncBoxes();
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        List<ResourceLocation> ids = new ArrayList<>(EditSession.ids());
        ids.sort(Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation id : ids) {
            if (id.equals(nodeId)) {
                continue;
            }
            JsonObject other = EditSession.copyOf(id);
            String iconId = other == null ? "minecraft:book" : str(displayOf(other), "icon", "minecraft:book");
            entries.add(new ListPickerScreen.Entry(id.toString(), nodeTitle(id.toString()), () -> stackOf(iconId)));
        }
        open(Component.translatable("gui.research_lib.edit.field.prerequisites"), withMissing(entries, prerequisites),
                true, prerequisites, chosen -> replace(prerequisites, chosen));
    }

    private void openElementItemPicker() {
        syncBoxes();
        open(Component.translatable("gui.research_lib.edit.field.element_items"), withMissing(itemEntries(), elementItems),
                true, elementItems, chosen -> replace(elementItems, chosen));
    }

    private void openElementBlockPicker() {
        syncBoxes();
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            Block block = BuiltInRegistries.BLOCK.get(id);
            Item asItem = block.asItem();
            if (asItem == Items.AIR && block == net.minecraft.world.level.block.Blocks.AIR) {
                continue;
            }
            String name = asItem != Items.AIR
                    ? new ItemStack(asItem).getHoverName().getString()
                    : Component.translatable(block.getDescriptionId()).getString();
            entries.add(new ListPickerScreen.Entry(id.toString(), name,
                    () -> asItem != Items.AIR ? new ItemStack(asItem) : new ItemStack(Items.BARRIER)));
        }
        entries.sort(Comparator.comparing(ListPickerScreen.Entry::id));
        open(Component.translatable("gui.research_lib.edit.field.element_blocks"), withMissing(entries, elementBlocks),
                true, elementBlocks, chosen -> replace(elementBlocks, chosen));
    }

    /** Recipes and (§89) brewing mixes in one list - brewing is a recipe to the player too. */
    private void openRecipePicker() {
        syncBoxes();
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
                ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                String label = (typeId != null ? "[" + typeId.getPath() + "] " : "") + recipe.getId().getPath();
                entries.add(new ListPickerScreen.Entry(recipe.getId().toString(), label, () -> {
                    try {
                        return recipe.getResultItem(level.registryAccess());
                    } catch (RuntimeException e) {
                        return ItemStack.EMPTY;
                    }
                }));
            }
            entries.sort(Comparator.comparing(ListPickerScreen.Entry::id));
        }
        List<ListPickerScreen.Entry> brewing = brewingEntries();
        List<String> selected = new ArrayList<>(recipeLocks);
        Set<String> knownBrewing = new java.util.HashSet<>();
        brewing.forEach(e -> knownBrewing.add(e.id()));
        for (Brewing b : brewingLocks) {
            String id = brewingId(b);
            selected.add(id);
            if (knownBrewing.add(id)) {
                brewing.add(0, new ListPickerScreen.Entry(id, brewingLabel(b), () -> brewingIcon(b)));
            }
        }
        List<ListPickerScreen.Entry> all = new ArrayList<>(brewing);
        all.addAll(entries);
        open(Component.translatable("gui.research_lib.edit.field.unlock_recipes"), withMissing(all, selected),
                true, selected, chosen -> {
                    recipeLocks.clear();
                    brewingLocks.clear();
                    for (String id : chosen) {
                        Brewing b = parseBrewingId(id);
                        if (b != null) {
                            brewingLocks.add(b);
                        } else {
                            recipeLocks.add(id);
                        }
                    }
                });
    }

    /**
     * §89: every brewing mix as a pickable "recipe" - through Forge's {@code BrewingRecipeRegistry},
     * so mod-added brewing recipes show up too. A mix that only changes the bottle (gunpowder →
     * splash, dragon's breath → lingering) is listed once per ingredient as "any potion" instead of
     * once per potion.
     */
    private static List<ListPickerScreen.Entry> brewingEntries() {
        List<ListPickerScreen.Entry> out = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        List<ResourceLocation> potions = new ArrayList<>(BuiltInRegistries.POTION.keySet());
        potions.sort(Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation itemId : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(itemId);
            if (item == Items.AIR) {
                continue;
            }
            ItemStack ingredient = new ItemStack(item);
            if (!net.minecraftforge.common.brewing.BrewingRecipeRegistry.isValidIngredient(ingredient)) {
                continue;
            }
            for (ResourceLocation potionId : potions) {
                ItemStack input = potionStack(potionId.toString());
                ItemStack output;
                try {
                    if (!net.minecraftforge.common.brewing.BrewingRecipeRegistry.hasOutput(input, ingredient)) {
                        continue;
                    }
                    output = net.minecraftforge.common.brewing.BrewingRecipeRegistry.getOutput(input, ingredient);
                } catch (RuntimeException e) {
                    continue;
                }
                if (output.isEmpty()) {
                    continue;
                }
                Brewing brewing;
                if (output.getItem() != Items.POTION) {
                    brewing = new Brewing(itemId.toString(), null, null); // bottle change: any potion
                } else {
                    ResourceLocation result = BuiltInRegistries.POTION.getKey(
                            net.minecraft.world.item.alchemy.PotionUtils.getPotion(output));
                    brewing = new Brewing(itemId.toString(), potionId.toString(), result == null ? null : result.toString());
                }
                String id = brewingId(brewing);
                if (seen.add(id)) {
                    out.add(new ListPickerScreen.Entry(id, brewingLabel(brewing), () -> brewingIcon(brewing)));
                }
            }
        }
        out.sort(Comparator.comparing(ListPickerScreen.Entry::label));
        return out;
    }

    /** §89: a whole recipe type = "processing in this machine". Lists every type the client has recipes of. */
    private void openMachinePicker() {
        syncBoxes();
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
                ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (typeId != null) {
                    counts.merge(typeId, 1, Integer::sum);
                }
            }
        }
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> e : counts.entrySet()) {
            ResourceLocation typeId = e.getKey();
            entries.add(new ListPickerScreen.Entry(typeId.toString(),
                    Component.translatable("gui.research_lib.edit.machine_label", RecipeTypeMachines.name(typeId), e.getValue()).getString(),
                    () -> RecipeTypeMachines.icon(typeId)));
        }
        entries.sort(Comparator.comparing(ListPickerScreen.Entry::id));
        open(Component.translatable("gui.research_lib.edit.field.unlock_machines"), withMissing(entries, recipeTypeLocks),
                true, recipeTypeLocks, chosen -> replace(recipeTypeLocks, chosen));
    }

    private static final String BREWING_PREFIX = "brewing|";

    private static String brewingId(Brewing b) {
        return BREWING_PREFIX + b.ingredient() + "|" + (b.basePotion() == null ? ANY : b.basePotion())
                + "|" + (b.resultPotion() == null ? ANY : b.resultPotion());
    }

    private static Brewing parseBrewingId(String id) {
        if (!id.startsWith(BREWING_PREFIX)) {
            return null;
        }
        String[] parts = id.substring(BREWING_PREFIX.length()).split("\\|", -1);
        if (parts.length != 3 || parts[0].isEmpty()) {
            return null;
        }
        return new Brewing(parts[0], ANY.equals(parts[1]) ? null : parts[1], ANY.equals(parts[2]) ? null : parts[2]);
    }

    private static String brewingLabel(Brewing b) {
        String ingredient = itemNameStatic(b.ingredient());
        if (b.basePotion() == null) {
            return Component.translatable("gui.research_lib.edit.brewing_any", ingredient).getString();
        }
        return Component.translatable("gui.research_lib.edit.brewing_label", potionName(b.basePotion()), ingredient,
                potionName(b.resultPotion())).getString();
    }

    private static ItemStack brewingIcon(Brewing b) {
        return b.resultPotion() != null ? potionStack(b.resultPotion()) : stackOf(b.ingredient());
    }

    private static ItemStack recipeRowIcon(String id) {
        Brewing b = parseBrewingId(id);
        return b != null ? brewingIcon(b) : recipeStackOf(id);
    }

    private List<Component> recipeRowTooltip(String id) {
        Brewing b = parseBrewingId(id);
        return List.of(Component.literal(b != null ? brewingLabel(b) : id));
    }

    private void removeRecipeRowEntry(String id) {
        Brewing b = parseBrewingId(id);
        if (b != null) {
            brewingLocks.remove(b);
        } else {
            recipeLocks.remove(id);
        }
    }

    private static ItemStack machineIcon(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? new ItemStack(Items.BARRIER) : RecipeTypeMachines.icon(rl);
    }

    private static String machineName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? id : RecipeTypeMachines.name(rl);
    }

    private static String itemNameStatic(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return id;
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(rl)).getHoverName().getString();
    }

    /** §88: every action id the editor knows of - the Tier1 five plus whatever any node uses -
     * and anything typed into the search box (a Tier2/KubeJS action id need not be known here). */
    private void openActionPicker() {
        syncBoxes();
        Set<String> ids = new LinkedHashSet<>(BUILTIN_ACTIONS);
        for (ResourceLocation id : EditSession.ids()) {
            JsonObject other = EditSession.copyOf(id);
            if (other != null && other.has("locks") && other.get("locks").isJsonArray()) {
                for (JsonElement el : other.getAsJsonArray("locks")) {
                    if (el.isJsonObject() && "research_lib:action".equals(str(el.getAsJsonObject(), "type", ""))) {
                        String action = str(el.getAsJsonObject(), "action", "");
                        if (!action.isEmpty()) {
                            ids.add(action);
                        }
                    }
                }
            }
        }
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        for (String id : ids) {
            // §93: the action's representative item (ActionIcons) instead of a lever for every row.
            ResourceLocation rl = ResourceLocation.tryParse(id);
            ItemStack icon = rl == null ? new ItemStack(Items.LEVER)
                    : com.yuhhamu.researchlib.client.ui.ActionIcons.iconFor(rl)
                            .map(item -> new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item)))
                            .orElseGet(() -> new ItemStack(Items.LEVER));
            entries.add(new ListPickerScreen.Entry(id, actionName(id), () -> icon));
        }
        entries.sort(Comparator.comparing(ListPickerScreen.Entry::label));
        Minecraft.getInstance().setScreen(new ListPickerScreen(Component.translatable("gui.research_lib.edit.field.unlock_actions"),
                this, withMissing(entries, actionLocks), true, new ArrayList<>(actionLocks),
                chosen -> replace(actionLocks, chosen), true));
    }

    private void open(Component pickerTitle, List<ListPickerScreen.Entry> entries, boolean multi,
                      List<String> selected, Consumer<List<String>> onDone) {
        Minecraft.getInstance().setScreen(new ListPickerScreen(pickerTitle, this, entries, multi,
                new ArrayList<>(selected), onDone));
    }

    private static List<ListPickerScreen.Entry> itemEntries() {
        List<ListPickerScreen.Entry> entries = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            entries.add(new ListPickerScreen.Entry(id.toString(), new ItemStack(item).getHoverName().getString(),
                    () -> new ItemStack(item)));
        }
        entries.sort(Comparator.comparing(ListPickerScreen.Entry::id));
        return entries;
    }

    /** Entries already chosen but no longer in the registry/list stay visible (and so stay removable). */
    private static List<ListPickerScreen.Entry> withMissing(List<ListPickerScreen.Entry> entries, List<String> selected) {
        Set<String> known = new LinkedHashSet<>();
        for (ListPickerScreen.Entry e : entries) {
            known.add(e.id());
        }
        List<ListPickerScreen.Entry> out = new ArrayList<>(entries);
        for (String id : selected) {
            if (known.add(id)) {
                out.add(0, new ListPickerScreen.Entry(id, id, null));
            }
        }
        return out;
    }

    private static void replace(List<String> target, List<String> chosen) {
        target.clear();
        target.addAll(chosen);
    }

    // ------------------------------------------------------------------ names and icons

    private static ItemStack stackOf(String itemId) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return new ItemStack(Items.BARRIER);
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    private String itemName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return id;
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(rl)).getHoverName().getString();
    }

    private String blockName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) {
            return id;
        }
        Block block = BuiltInRegistries.BLOCK.get(rl);
        Item asItem = block.asItem();
        return asItem != Items.AIR
                ? new ItemStack(asItem).getHoverName().getString()
                : Component.translatable(block.getDescriptionId()).getString();
    }

    /** A pack is stored as its research_conversion id; show the conversion's input item name. */
    private String packName(String conversionId) {
        ResourceLocation rl = ResourceLocation.tryParse(conversionId);
        if (rl != null) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(rl);
            if (conversion != null && conversion.item().isPresent()) {
                return itemName(conversion.item().get().toString());
            }
        }
        return conversionId;
    }

    private static String actionName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return id;
        }
        String name = com.yuhhamu.researchlib.core.lock.ActionLockSupport.actionDisplayName(rl).getString();
        return name.equals(rl.toString()) ? rl.getPath() : name; // no translation: the bare path reads better
    }

    private static ItemStack potionStack(String id) {
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.POTION.containsKey(rl)) {
            return new ItemStack(Items.GLASS_BOTTLE);
        }
        return net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), BuiltInRegistries.POTION.get(rl));
    }

    private static String potionName(String id) {
        if (id == null || ANY.equals(id)) {
            return Component.translatable("gui.research_lib.edit.any").getString();
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.POTION.containsKey(rl)) {
            return id;
        }
        return potionStack(id).getHoverName().getString();
    }

    private static String nodeTitle(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        JsonObject other = rl == null ? null : EditSession.copyOf(rl);
        if (other == null) {
            return id;
        }
        String raw = str(displayOf(other), "title", "");
        return raw.isEmpty() ? id : Component.translatable(raw).getString();
    }


    /** The science packs a node can require: every item in the pack tag that has a conversion. */
    private static List<String> availablePacks() {
        Map<ResourceLocation, TreeSyncPacket.ConversionEntry> byItem = new HashMap<>();
        for (TreeSyncPacket.ConversionEntry entry : ClientResearchTreeData.conversions()) {
            entry.item().ifPresent(id -> byItem.put(id, entry));
        }
        List<TreeSyncPacket.ConversionEntry> found = new ArrayList<>();
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(SCIENCE_PACK_TAG)) {
            TreeSyncPacket.ConversionEntry conversion = byItem.get(BuiltInRegistries.ITEM.getKey(holder.value()));
            if (conversion != null && !found.contains(conversion)) {
                found.add(conversion);
            }
        }
        List<String> out = new ArrayList<>();
        for (TreeSyncPacket.ConversionEntry conversion : found) {
            out.add(conversion.id().toString());
        }
        return out;
    }

    /** A pack is stored as its research_conversion id; its icon is the conversion's input item. */
    private static ItemStack packIcon(String conversionId) {
        ResourceLocation rl = ResourceLocation.tryParse(conversionId);
        if (rl != null) {
            TreeSyncPacket.ConversionEntry conversion = ClientResearchTreeData.conversion(rl);
            if (conversion != null && conversion.item().isPresent()) {
                return stackOf(conversion.item().get().toString());
            }
        }
        return new ItemStack(Items.BARRIER);
    }

    private static ItemStack nodeIconOf(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        JsonObject other = rl == null ? null : EditSession.copyOf(rl);
        if (other == null) {
            return new ItemStack(Items.BARRIER);
        }
        return stackOf(str(displayOf(other), "icon", "minecraft:book"));
    }

    private static ItemStack blockStackOf(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) {
            return new ItemStack(Items.BARRIER);
        }
        Item asItem = BuiltInRegistries.BLOCK.get(rl).asItem();
        return asItem == Items.AIR ? new ItemStack(Items.BARRIER) : new ItemStack(asItem);
    }

    private static ItemStack recipeStackOf(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        var level = Minecraft.getInstance().level;
        if (rl == null || level == null) {
            return new ItemStack(Items.BARRIER);
        }
        return level.getRecipeManager().byKey(rl).map(recipe -> {
            try {
                ItemStack result = recipe.getResultItem(level.registryAccess());
                return result.isEmpty() ? new ItemStack(Items.CRAFTING_TABLE) : result;
            } catch (RuntimeException e) {
                return new ItemStack(Items.CRAFTING_TABLE);
            }
        }).orElseGet(() -> new ItemStack(Items.BARRIER));
    }

    private static ItemStack tabIcon(Tab tab) {
        return switch (tab) {
            case BASIC -> new ItemStack(Items.NAME_TAG);
            case COST -> new ItemStack(ModItems.PRIMITIVE_SCIENCE_PACK.get());
            case PREREQ -> new ItemStack(Items.CHAIN);
            case UNLOCK -> new ItemStack(Items.TRIPWIRE_HOOK);
            case LAYOUT -> new ItemStack(Items.COMPASS);
        };
    }

    // ------------------------------------------------------------------ rendering and input

    private int tabWidth() {
        return (PANEL_WIDTH - 16) / Tab.values().length;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderVeil(graphics, mouseX, mouseY, partialTick);
        graphics.fill(panelX - 1, panelY - 1, panelX + PANEL_WIDTH + 1, panelY + PANEL_HEIGHT + 1, 0xFF000000);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, COLOR_PANEL);

        renderCard(graphics);
        renderTabs(graphics, mouseX, mouseY);
        for (Label label : labels) {
            graphics.drawString(font, label.text(), label.x(), label.y(), 0xFFD0D0D0, false);
        }
        if (tab == Tab.COST) {
            int seconds = clampInt(secondsText, 10, 1, MAX_SECONDS);
            int times = clampInt(timesText, 1, 1, ResearchLevels.MAX_SCALED_TIMES);
            if (timesBox != null) {
                String total = Component.translatable("gui.research_lib.edit.total_seconds", (long) seconds * times).getString();
                graphics.drawString(font, total, valueX() + 98, timesBox.getY() + 4, 0xFF909090, false);
            }
        }

        GridSlot hovered = null;
        for (GridSlot slot : gridSlots) {
            boolean over = mouseX >= slot.x() && mouseX < slot.x() + slot.w() && mouseY >= slot.y() && mouseY < slot.y() + SLOT;
            drawSlot(graphics, slot, over);
            if (over) {
                hovered = slot;
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
        EditSession.renderStatus(graphics, font, panelX + (PANEL_WIDTH - 140) / 2, panelY + PANEL_HEIGHT - 19);

        updateTagSuggestions();
        if (!tagSuggestions.isEmpty()) {
            renderTagSuggestions(graphics, mouseX, mouseY);
            return; // the list covers whatever a tooltip would point at
        }

        if (hovered != null && hovered.tooltip() != null && !hovered.tooltip().isEmpty()) {
            graphics.renderComponentTooltip(font, hovered.tooltip(), mouseX, mouseY);
        } else {
            Tab overTab = tabAt(mouseX, mouseY);
            if (overTab != null && tabWidth() < 40) {
                graphics.renderTooltip(font, Component.translatable("gui.research_lib.edit.tab." + overTab.key), mouseX, mouseY);
            }
        }
    }

    /** The node as the tree will draw it, following the edits live. */
    private void renderCard(GuiGraphics graphics) {
        syncBoxes();
        int x = panelX + 8;
        int y = panelY + CARD_TOP;
        List<ItemStack> packIcons = new ArrayList<>();
        for (String id : packs) {
            packIcons.add(packIcon(id));
        }
        IconGridCell.draw(graphics, font, stackOf(icon), x, y, IconGridCell.SIZE, 0xFF3C3C3C,
                List.of(new IconGridCell.Border(0xFF8A8A8A, 1)), null, false, List.of(), 0, 0, null, packIcons);

        int textX = x + IconGridCell.SIZE + 8;
        int textW = PANEL_WIDTH - 16 - IconGridCell.SIZE - 8;
        String name = title.isBlank() ? nodeId.getPath() : Component.translatable(title).getString();
        graphics.drawString(font, GuiText.truncate(font, name, textW), textX, y + 2, 0xFFFFFFFF, false);
        String time;
        if (packs.isEmpty()) {
            time = Component.translatable("gui.research_lib.edit.no_cost").getString();
        } else {
            int seconds = clampInt(secondsText, 10, 1, MAX_SECONDS);
            int times = clampInt(timesText, 1, 1, ResearchLevels.MAX_SCALED_TIMES);
            time = Component.translatable("gui.research_lib.edit.time_summary", seconds, times).getString();
        }
        graphics.drawString(font, GuiText.truncate(font, time, textW), textX, y + 13, 0xFFC0C0C0, false);
        graphics.drawString(font, GuiText.truncate(font, nodeId.toString(), textW), textX, y + 24, 0xFF707070, false);
    }

    private void renderTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        int w = tabWidth();
        int top = panelY + TABS_TOP;
        graphics.fill(panelX + 6, top + TAB_HEIGHT, panelX + PANEL_WIDTH - 6, top + TAB_HEIGHT + 1, 0xFF555555);
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            int x = panelX + 8 + i * w;
            boolean current = tabs[i] == tab;
            boolean over = mouseX >= x && mouseX < x + w - 2 && mouseY >= top && mouseY < top + TAB_HEIGHT;
            int bg = current ? COLOR_PANEL : over ? 0xFF353535 : COLOR_TAB;
            graphics.fill(x, top, x + w - 2, top + TAB_HEIGHT + (current ? 1 : 0), bg);
            if (current) {
                graphics.fill(x, top, x + w - 2, top + 1, 0xFF8A8A8A);
                graphics.fill(x, top, x + 1, top + TAB_HEIGHT, 0xFF555555);
                graphics.fill(x + w - 3, top, x + w - 2, top + TAB_HEIGHT, 0xFF555555);
            }
            graphics.renderItem(tabIcon(tabs[i]), x + 3, top + 2);
            if (w >= 40) {
                String text = GuiText.truncate(font, Component.translatable("gui.research_lib.edit.tab." + tabs[i].key).getString(), w - 26);
                graphics.drawString(font, text, x + 21, top + 6, current ? 0xFFFFFFFF : 0xFFA0A0A0, false);
            }
        }
    }

    // ------------------------------------------------------------------ §88 tag completion

    private static final int SUGGESTION_ROW = 11;
    private static final int SUGGESTION_MAX = 6;

    /** Every tag any node in the editor uses (computed once per screen). */
    private Set<String> knownTags() {
        if (knownTags == null) {
            Set<String> tags = new java.util.TreeSet<>();
            for (ResourceLocation id : EditSession.ids()) {
                JsonObject other = EditSession.copyOf(id);
                if (other != null) {
                    tags.addAll(strings(other, "tags"));
                }
            }
            knownTags = tags;
        }
        return knownTags;
    }

    /** The tags matching the word being typed (after the last comma), minus the ones already entered. */
    private void updateTagSuggestions() {
        if (tagsBox == null || !tagsBox.isFocused()) {
            tagSuggestions = List.of();
            return;
        }
        String text = tagsBox.getValue();
        int comma = text.lastIndexOf(',');
        String word = text.substring(comma + 1).trim().toLowerCase(java.util.Locale.ROOT);
        Set<String> entered = new java.util.HashSet<>();
        for (String raw : text.substring(0, Math.max(0, comma)).split(",")) {
            entered.add(raw.trim());
        }
        List<String> starts = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        for (String tag : knownTags()) {
            if (entered.contains(tag) || tag.equals(word)) {
                continue;
            }
            String lower = tag.toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith(word)) {
                starts.add(tag);
            } else if (!word.isEmpty() && lower.contains(word)) {
                contains.add(tag);
            }
        }
        starts.addAll(contains);
        List<String> next = starts.size() > SUGGESTION_MAX ? starts.subList(0, SUGGESTION_MAX) : starts;
        if (!next.equals(tagSuggestions)) {
            tagSuggestions = List.copyOf(next);
            tagSuggestionIndex = 0;
        }
    }

    private int suggestionTop() {
        int listH = tagSuggestions.size() * SUGGESTION_ROW + 2;
        int below = tagsBox.getY() + WIDGET_HEIGHT + 1;
        return below + listH <= height - 2 ? below : tagsBox.getY() - listH - 1;
    }

    private void renderTagSuggestions(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = tagsBox.getX();
        int w = tagsBox.getWidth();
        int top = suggestionTop();
        int listH = tagSuggestions.size() * SUGGESTION_ROW + 2;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(x, top, x + w, top + listH, 0xFF606060);
        graphics.fill(x + 1, top + 1, x + w - 1, top + listH - 1, 0xFF1A1A1A);
        for (int i = 0; i < tagSuggestions.size(); i++) {
            int rowY = top + 1 + i * SUGGESTION_ROW;
            boolean over = mouseX >= x && mouseX < x + w && mouseY >= rowY && mouseY < rowY + SUGGESTION_ROW;
            if (over) {
                tagSuggestionIndex = i;
            }
            if (i == tagSuggestionIndex) {
                graphics.fill(x + 1, rowY, x + w - 1, rowY + SUGGESTION_ROW, 0xFF3A3A3A);
            }
            graphics.drawString(font, GuiText.truncate(font, tagSuggestions.get(i), w - 8), x + 4, rowY + 2,
                    i == tagSuggestionIndex ? 0xFFFFFF80 : 0xFFD0D0D0, false);
        }
        if (tagSuggestionIndex == 0 && !tagSuggestions.isEmpty()) {
            String hint = "Tab";
            graphics.drawString(font, hint, x + w - 4 - font.width(hint), top + 3, 0xFF707070, false);
        }
        graphics.pose().popPose();
    }

    /** Puts {@code tag} in place of the word being typed and starts the next one. */
    private void acceptTag(String tag) {
        String text = tagsBox.getValue();
        int comma = text.lastIndexOf(',');
        String prefix = comma < 0 ? "" : text.substring(0, comma + 1) + " ";
        tagsBox.setValue(prefix + tag + ", ");
        tagsBox.moveCursorToEnd();
        tagsText = tagsBox.getValue();
        setFocused(tagsBox);
        tagsBox.setFocused(true);
        updateTagSuggestions();
    }

    private int suggestionAt(double mouseX, double mouseY) {
        if (tagSuggestions.isEmpty() || tagsBox == null) {
            return -1;
        }
        int top = suggestionTop() + 1;
        if (mouseX < tagsBox.getX() || mouseX >= tagsBox.getX() + tagsBox.getWidth() || mouseY < top) {
            return -1;
        }
        int i = (int) ((mouseY - top) / SUGGESTION_ROW);
        return i >= 0 && i < tagSuggestions.size() ? i : -1;
    }

    private Tab tabAt(double mouseX, double mouseY) {
        int w = tabWidth();
        int top = panelY + TABS_TOP;
        if (mouseY < top || mouseY >= top + TAB_HEIGHT || mouseX < panelX + 8) {
            return null;
        }
        int i = (int) ((mouseX - panelX - 8) / w);
        return i >= 0 && i < Tab.values().length ? Tab.values()[i] : null;
    }

    private void drawSlot(GuiGraphics graphics, GridSlot slot, boolean over) {
        int x = slot.x();
        int y = slot.y();
        int edge = slot.on() ? COLOR_ON : COLOR_SLOT_EDGE;
        int w = slot.w();
        graphics.fill(x, y, x + w, y + SLOT, edge);
        graphics.fill(x + 1, y + 1, x + w - 1, y + SLOT - 1, over ? 0xFF3A3A3A : COLOR_SLOT);
        if (!slot.icon().isEmpty()) {
            graphics.renderItem(slot.icon(), x + 1, y + 1);
        }
        if (slot.text() != null) {
            int tw = font.width(slot.text());
            graphics.drawString(font, slot.text(), x + (w - tw) / 2 + 1, y + 5, 0xFFE0E0E0, false);
        }
        if (slot.dim()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.fill(x + 1, y + 1, x + w - 1, y + SLOT - 1, 0xA0161616);
            graphics.pose().popPose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int suggestion = suggestionAt(mouseX, mouseY);
        if (suggestion >= 0 && button == 0) {
            acceptTag(tagSuggestions.get(suggestion));
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        Tab clickedTab = tabAt(mouseX, mouseY);
        if (clickedTab != null && button == 0) {
            playClick();
            switchTab(clickedTab);
            return true;
        }
        for (GridSlot slot : new ArrayList<>(gridSlots)) {
            if (mouseX >= slot.x() && mouseX < slot.x() + slot.w() && mouseY >= slot.y() && mouseY < slot.y() + SLOT) {
                Runnable action = button == 1 ? slot.right() : button == 0 ? slot.left() : null;
                if (action != null) {
                    playClick();
                    syncBoxes();
                    action.run();
                    return true;
                }
            }
        }
        return false;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!tagSuggestions.isEmpty() && tagsBox != null && tagsBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_TAB || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                acceptTag(tagSuggestions.get(Math.min(tagSuggestionIndex, tagSuggestions.size() - 1)));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
                int n = tagSuggestions.size();
                tagSuggestionIndex = (tagSuggestionIndex + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : n - 1)) % n;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                tagsBox.setFocused(false);
                setFocused(null);
                tagSuggestions = List.of();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeToParent();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------ JSON helpers

    private static JsonObject displayOf(JsonObject node) {
        if (!node.has("display") || !node.get("display").isJsonObject()) {
            node.add("display", new JsonObject());
        }
        return node.getAsJsonObject("display");
    }

    private static String str(JsonObject obj, String key, String fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    private static List<String> strings(JsonObject obj, String key) {
        List<String> out = new ArrayList<>();
        if (obj != null && obj.has(key) && obj.get(key).isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray(key)) {
                if (el.isJsonPrimitive()) {
                    out.add(el.getAsString());
                }
            }
        }
        return out;
    }

    private static boolean sameElements(JsonArray a, JsonArray b) {
        if (a.size() != b.size()) {
            return false;
        }
        List<String> left = new ArrayList<>();
        List<String> right = new ArrayList<>();
        a.forEach(e -> left.add(e.toString()));
        b.forEach(e -> right.add(e.toString()));
        left.sort(null);
        right.sort(null);
        return left.equals(right);
    }

    private static void keepKinds(JsonObject lock, String listKey, String selectorKey, List<String> selectors, Map<String, JsonArray> kinds) {
        if (!lock.has(listKey) || !lock.get(listKey).isJsonArray()) {
            return;
        }
        for (JsonElement el : lock.getAsJsonArray(listKey)) {
            if (el.isJsonObject() && el.getAsJsonObject().has(selectorKey) && el.getAsJsonObject().get(selectorKey).isJsonPrimitive()) {
                String selector = el.getAsJsonObject().get(selectorKey).getAsString();
                selectors.add(selector);
                if (el.getAsJsonObject().has("kinds") && el.getAsJsonObject().get("kinds").isJsonArray()) {
                    kinds.put(selector, el.getAsJsonObject().getAsJsonArray("kinds").deepCopy());
                }
            }
        }
    }

    private static JsonArray withKinds(List<String> selectors, String selectorKey, Map<String, JsonArray> kinds) {
        JsonArray array = new JsonArray();
        for (String selector : selectors) {
            JsonArray k = kinds.get(selector);
            if (k == null) {
                array.add(selector);
            } else {
                JsonObject entry = new JsonObject();
                entry.addProperty(selectorKey, selector);
                entry.add("kinds", k.deepCopy());
                array.add(entry);
            }
        }
        return array;
    }

    private static JsonArray toArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    private static void putOrRemove(JsonObject obj, String key, JsonArray value) {
        if (value.size() == 0) {
            obj.remove(key);
        } else {
            obj.add(key, value);
        }
    }

    private static int clampInt(String text, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(text.trim())));
        } catch (NumberFormatException e) {
            return Math.max(min, Math.min(max, fallback));
        }
    }
}
