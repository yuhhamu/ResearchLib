package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.typings.Param;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/**
 * §96: {@code event.node(id)} - builds a {@code research_node} in the published file format
 * ({@code core.spec.NodeFormat}). Every method returns the builder, KubeJS-style.
 *
 * <p>Selectors follow KubeJS: recipes like a {@code RecipeFilter} ({@code 'minecraft:furnace'},
 * {@code {output: '#minecraft:beds'}}, {@code {type: 'minecraft:smelting'}}, {@code {mod: 'create'}}),
 * items and blocks like an item string ({@code 'minecraft:stone'}, {@code '#forge:ingots'},
 * {@code '@create'}, {@code /regex/}). Every list argument also takes a single value.</p>
 */
@Info("Builds one research node (ResearchLibEvents.define). Every method returns the builder.")
public class NodeBuilderJS {

    private final ResourceLocation id;
    private final JsonObject json = new JsonObject();

    NodeBuilderJS(ResourceLocation id) {
        this.id = id;
        json.addProperty("name", id.getPath());
        json.addProperty("icon", "minecraft:book");
    }

    @Info("The node id.")
    public String getId() {
        return id.toString();
    }

    // ---- display

    /** The tree this node belongs to (required). */
    @Info(value = "The tree this node belongs to (required).", params = {@Param(name = "treeId", value = "Research tree id")})
    public NodeBuilderJS tree(String treeId) {
        json.addProperty("tree", treeId);
        return this;
    }

    /** Display name (text or a translation key). */
    @Info("Display name: text or a translation key.")
    public NodeBuilderJS name(String name) {
        json.addProperty("name", name);
        return this;
    }

    /** KubeJS-style alias of {@link #name}. */
    @Info("Display name: text or a translation key (alias of name).")
    public NodeBuilderJS displayName(String name) {
        return name(name);
    }

    @Info("Description: text or a translation key.")
    public NodeBuilderJS description(String text) {
        json.addProperty("description", text);
        return this;
    }

    @Info("Item shown as the node icon.")
    public NodeBuilderJS icon(String item) {
        json.addProperty("icon", item);
        return this;
    }

    /** Order among siblings in the tree (smaller first). */
    @Info("Order among siblings in the tree, smaller first.")
    public NodeBuilderJS sort(int sort) {
        json.addProperty("sort", sort);
        return this;
    }

    /** No unlock toast / chat line for this node. */
    @Info("No unlock toast or chat line for this node.")
    public NodeBuilderJS silent() {
        json.addProperty("silent", true);
        return this;
    }

    /** Search tags. */
    @Info("Search tags.")
    public NodeBuilderJS tags(Object tags) {
        json.add("tags", Json.array(tags));
        return this;
    }

    /** Hand-placed position on the tree canvas (slot units); omit for the automatic layout. */
    @Info("Hand-placed position on the tree canvas, in slots. Omit it for the automatic layout.")
    public NodeBuilderJS position(int x, int y) {
        JsonObject pos = new JsonObject();
        pos.addProperty("x", x);
        pos.addProperty("y", y);
        json.add("position", pos);
        return this;
    }

    // ---- requirements

    /** Prerequisite node ids. */
    @Info(value = "Prerequisite nodes.", params = {@Param(name = "nodeIds", value = "One node id or a list")})
    public NodeBuilderJS requires(Object nodeIds) {
        Json.array(nodeIds).forEach(Json.arrayIn(json, "requires")::add);
        return this;
    }

    /** Science pack cost: {@code packs} (one id or a list) are consumed together, {@code seconds} per cycle, {@code times} cycles. */
    @Info(value = "Science pack cost. The packs are consumed together, once per cycle.", params = {@Param(name = "packs", value = "One pack id or a list"), @Param(name = "seconds", value = "Seconds per cycle"), @Param(name = "times", value = "Number of cycles")})
    public NodeBuilderJS cost(Object packs, double seconds, int times) {
        JsonObject cost = new JsonObject();
        cost.add("packs", Json.array(packs));
        cost.addProperty("seconds", seconds);
        cost.addProperty("times", times);
        json.add("cost", cost);
        return this;
    }

    /** Levelled / infinite research: the same object a datapack writes under {@code "levels"}. */
    @Info("Levelled or infinite research: the same object a datapack writes under \"levels\".")
    public NodeBuilderJS levels(Object levels) {
        json.add("levels", Json.of(levels));
        return this;
    }

    /**
     * Unlocks the moment something happens instead of costing packs. {@code type}: craft_item,
     * pickup_item, smelt_item (item), mine_block, place_block (block), kill_entity (entity),
     * enter_dimension (dimension). {@code target} is that id / {@code #tag}, or an object with the fields.
     */
    @Info(value = "Unlocks when something happens, instead of costing packs.", params = {@Param(name = "type", value = "craft_item, pickup_item, smelt_item, mine_block, place_block, kill_entity or enter_dimension"), @Param(name = "target", value = "The item / block / entity / dimension id or #tag, or an object with the trigger fields")})
    public NodeBuilderJS trigger(String type, Object target) {
        JsonElement value = Json.of(target);
        JsonObject trigger = value.isJsonObject() ? value.getAsJsonObject().deepCopy() : new JsonObject();
        trigger.addProperty("type", type);
        if (!value.isJsonObject()) {
            String bare = type.contains(":") ? type.substring(type.indexOf(':') + 1) : type;
            String key = switch (bare) {
                case "mine_block", "place_block" -> "block";
                case "kill_entity" -> "entity";
                case "enter_dimension" -> "dimension";
                default -> "item";
            };
            trigger.add(key, value);
        }
        json.add("trigger", trigger);
        return this;
    }

    // ---- locks

    private JsonObject locks() {
        return Json.object(json, "locks");
    }

    /** Recipes that stay uncraftable until this research is done (KubeJS RecipeFilter style). */
    @Info(value = "Recipes that stay uncraftable until this research is done. KubeJS RecipeFilter style: 'minecraft:furnace', {output: '#minecraft:beds'}, {type: 'minecraft:smelting'}, {mod: 'create'}, '/regex/', or a list of these.", params = {@Param(name = "filters", value = "A recipe filter or a list")})
    public NodeBuilderJS lockRecipes(Object filters) {
        Json.array(filters).forEach(Json.arrayIn(locks(), "recipes")::add);
        return this;
    }

    @Info("One recipe filter (see lockRecipes).")
    public NodeBuilderJS lockRecipe(Object filter) {
        return lockRecipes(filter);
    }

    /** Items that cannot be used until this research is done (use, equip, tool; pickup only when asked). */
    @Info(value = "Items that cannot be used until this research is done: 'minecraft:stone', '#forge:ingots', '@create', '/regex/'. Without kinds this locks use, equip and tool, not pickup.", params = {@Param(name = "items", value = "One selector or a list")})
    public NodeBuilderJS lockItems(Object items) {
        Json.array(items).forEach(Json.arrayIn(locks(), "items")::add);
        return this;
    }

    @Info(value = "Items locked only for the given kinds: 'use' (right-click), 'pickup', 'equip' (armor, shield, Curios), 'tool' (attack, mining), 'install' (into a machine or tool as an upgrade, augment or module).", params = {@Param(name = "items", value = "One selector or a list"), @Param(name = "kinds", value = "One kind or a list")})
    public NodeBuilderJS lockItems(Object items, Object kinds) {
        JsonArray kindList = Json.array(kinds);
        for (JsonElement item : Json.array(items)) {
            JsonObject entry = new JsonObject();
            entry.add("item", item);
            entry.add("kinds", kindList.deepCopy());
            Json.arrayIn(locks(), "items").add(entry);
        }
        return this;
    }

    @Info("One item selector (see lockItems).")
    public NodeBuilderJS lockItem(Object item) {
        return lockItems(item);
    }

    @Info("One item selector, locked only for the given kinds (see lockItems).")
    public NodeBuilderJS lockItem(Object item, Object kinds) {
        return lockItems(item, kinds);
    }

    /** Blocks that cannot be placed until this research is done (place; break and use only when asked). */
    @Info(value = "Blocks that cannot be placed until this research is done: 'minecraft:stone', '#minecraft:logs', '@create', '/regex/'. Without kinds this locks placing only.", params = {@Param(name = "blocks", value = "One selector or a list")})
    public NodeBuilderJS lockBlocks(Object blocks) {
        Json.array(blocks).forEach(Json.arrayIn(locks(), "blocks")::add);
        return this;
    }

    @Info(value = "Blocks locked only for the given kinds: 'place', 'break', 'use' (right-click to open or operate).", params = {@Param(name = "blocks", value = "One selector or a list"), @Param(name = "kinds", value = "One kind or a list")})
    public NodeBuilderJS lockBlocks(Object blocks, Object kinds) {
        JsonArray kindList = Json.array(kinds);
        for (JsonElement block : Json.array(blocks)) {
            JsonObject entry = new JsonObject();
            entry.add("block", block);
            entry.add("kinds", kindList.deepCopy());
            Json.arrayIn(locks(), "blocks").add(entry);
        }
        return this;
    }

    @Info("One block selector (see lockBlocks).")
    public NodeBuilderJS lockBlock(Object block) {
        return lockBlocks(block);
    }

    @Info("One block selector, locked only for the given kinds (see lockBlocks).")
    public NodeBuilderJS lockBlock(Object block, Object kinds) {
        return lockBlocks(block, kinds);
    }

    /** Also hide this node's locked items and blocks from JEI. */
    @Info("Also hide this node's locked items and blocks from JEI.")
    public NodeBuilderJS hideFromJei() {
        locks().addProperty("hide_from_jei", true);
        return this;
    }

    /** Built-in actions (research_lib:elytra_flight, research_lib:villager_trading, ...). */
    @Info(value = "Actions locked until this research is done, e.g. research_lib:elytra_flight.", params = {@Param(name = "actions", value = "One action id or a list")})
    public NodeBuilderJS lockActions(Object actions) {
        Json.array(actions).forEach(Json.arrayIn(locks(), "actions")::add);
        return this;
    }

    @Info("One action id (see lockActions).")
    public NodeBuilderJS lockAction(Object action) {
        return lockActions(action);
    }

    /** Brewing with {@code ingredient}, from any potion. */
    @Info("Locks brewing with this ingredient, from any potion.")
    public NodeBuilderJS lockBrewing(String ingredient) {
        JsonObject b = new JsonObject();
        b.addProperty("ingredient", ingredient);
        Json.arrayIn(locks(), "brewing").add(b);
        return this;
    }

    /** Brewing {@code input} potion + {@code ingredient} -> {@code output} potion (MoreJS order: ingredient, input, output). */
    @Info(value = "Locks brewing input + ingredient -> output (MoreJS order). An empty input or output means any potion.", params = {@Param(name = "ingredient", value = "Ingredient item"), @Param(name = "input", value = "Base potion"), @Param(name = "output", value = "Resulting potion")})
    public NodeBuilderJS lockBrewing(String ingredient, String input, String output) {
        JsonObject b = new JsonObject();
        b.addProperty("ingredient", ingredient);
        if (input != null && !input.isEmpty()) {
            b.addProperty("input", input);
        }
        if (output != null && !output.isEmpty()) {
            b.addProperty("output", output);
        }
        Json.arrayIn(locks(), "brewing").add(b);
        return this;
    }

    // ---- on unlock

    /** Names sent to {@code ResearchLibEvents.fireEvent} when this research completes. */
    @Info(value = "Names sent to ResearchLibEvents.fireEvent when this research completes.", params = {@Param(name = "names", value = "One name or a list")})
    public NodeBuilderJS fireEvent(Object names) {
        Json.array(names).forEach(Json.arrayIn(json, "events")::add);
        return this;
    }

    /** Any other unlock effect, e.g. {@code {type: 'research_lib:attribute_bonus', attribute: ..., amount_per_level: 2}}. */
    @Info("Any other unlock effect, e.g. {type: 'research_lib:attribute_bonus', attribute: 'minecraft:generic.max_health', amount_per_level: 2}.")
    public NodeBuilderJS effect(Object effect) {
        Json.arrayIn(json, "effects").add(Json.of(effect));
        return this;
    }

    JsonObject json() {
        return json.deepCopy();
    }
}
