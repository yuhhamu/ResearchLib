package com.yuhhamu.researchlib.core.compat.kubejs;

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
public class NodeBuilderJS {

    private final ResourceLocation id;
    private final JsonObject json = new JsonObject();

    NodeBuilderJS(ResourceLocation id) {
        this.id = id;
        json.addProperty("name", id.getPath());
        json.addProperty("icon", "minecraft:book");
    }

    public String getId() {
        return id.toString();
    }

    // ---- display

    /** The tree this node belongs to (required). */
    public NodeBuilderJS tree(String treeId) {
        json.addProperty("tree", treeId);
        return this;
    }

    /** Display name (text or a translation key). */
    public NodeBuilderJS name(String name) {
        json.addProperty("name", name);
        return this;
    }

    /** KubeJS-style alias of {@link #name}. */
    public NodeBuilderJS displayName(String name) {
        return name(name);
    }

    public NodeBuilderJS description(String text) {
        json.addProperty("description", text);
        return this;
    }

    public NodeBuilderJS icon(String item) {
        json.addProperty("icon", item);
        return this;
    }

    /** Order among siblings in the tree (smaller first). */
    public NodeBuilderJS sort(int sort) {
        json.addProperty("sort", sort);
        return this;
    }

    /** No unlock toast / chat line for this node. */
    public NodeBuilderJS silent() {
        json.addProperty("silent", true);
        return this;
    }

    /** Search tags. */
    public NodeBuilderJS tags(Object tags) {
        json.add("tags", Json.array(tags));
        return this;
    }

    /** Hand-placed position on the tree canvas (slot units); omit for the automatic layout. */
    public NodeBuilderJS position(int x, int y) {
        JsonObject pos = new JsonObject();
        pos.addProperty("x", x);
        pos.addProperty("y", y);
        json.add("position", pos);
        return this;
    }

    // ---- requirements

    /** Prerequisite node ids. */
    public NodeBuilderJS requires(Object nodeIds) {
        Json.array(nodeIds).forEach(Json.arrayIn(json, "requires")::add);
        return this;
    }

    /** Science pack cost: {@code packs} (one id or a list) are consumed together, {@code seconds} per cycle, {@code times} cycles. */
    public NodeBuilderJS cost(Object packs, double seconds, int times) {
        JsonObject cost = new JsonObject();
        cost.add("packs", Json.array(packs));
        cost.addProperty("seconds", seconds);
        cost.addProperty("times", times);
        json.add("cost", cost);
        return this;
    }

    /** Levelled / infinite research: the same object a datapack writes under {@code "levels"}. */
    public NodeBuilderJS levels(Object levels) {
        json.add("levels", Json.of(levels));
        return this;
    }

    /**
     * Unlocks the moment something happens instead of costing packs. {@code type}: craft_item,
     * pickup_item, smelt_item (item), mine_block, place_block (block), kill_entity (entity),
     * enter_dimension (dimension). {@code target} is that id / {@code #tag}, or an object with the fields.
     */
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
    public NodeBuilderJS lockRecipes(Object filters) {
        Json.array(filters).forEach(Json.arrayIn(locks(), "recipes")::add);
        return this;
    }

    public NodeBuilderJS lockRecipe(Object filter) {
        return lockRecipes(filter);
    }

    /** Items that cannot be picked up or used until this research is done. */
    public NodeBuilderJS lockItems(Object items) {
        Json.array(items).forEach(Json.arrayIn(locks(), "items")::add);
        return this;
    }

    public NodeBuilderJS lockItem(Object item) {
        return lockItems(item);
    }

    /** Blocks that cannot be placed until this research is done. */
    public NodeBuilderJS lockBlocks(Object blocks) {
        Json.array(blocks).forEach(Json.arrayIn(locks(), "blocks")::add);
        return this;
    }

    public NodeBuilderJS lockBlock(Object block) {
        return lockBlocks(block);
    }

    /** Also hide this node's locked items and blocks from JEI. */
    public NodeBuilderJS hideFromJei() {
        locks().addProperty("hide_from_jei", true);
        return this;
    }

    /** Built-in actions (research_lib:elytra_flight, research_lib:villager_trading, ...). */
    public NodeBuilderJS lockActions(Object actions) {
        Json.array(actions).forEach(Json.arrayIn(locks(), "actions")::add);
        return this;
    }

    public NodeBuilderJS lockAction(Object action) {
        return lockActions(action);
    }

    /** Brewing with {@code ingredient}, from any potion. */
    public NodeBuilderJS lockBrewing(String ingredient) {
        JsonObject b = new JsonObject();
        b.addProperty("ingredient", ingredient);
        Json.arrayIn(locks(), "brewing").add(b);
        return this;
    }

    /** Brewing {@code input} potion + {@code ingredient} -> {@code output} potion (MoreJS order: ingredient, input, output). */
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
    public NodeBuilderJS fireEvent(Object names) {
        Json.array(names).forEach(Json.arrayIn(json, "events")::add);
        return this;
    }

    /** Any other unlock effect, e.g. {@code {type: 'research_lib:attribute_bonus', attribute: ..., amount_per_level: 2}}. */
    public NodeBuilderJS effect(Object effect) {
        Json.arrayIn(json, "effects").add(Json.of(effect));
        return this;
    }

    JsonObject json() {
        return json.deepCopy();
    }
}
