package com.yuhhamu.researchlib.core.spec;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;

/**
 * §96 (2026-12-03, ユーザー指示「公開前に書式の変更を依頼します / KubeJS単体での記述ができるようにしてください、
 * レシピの指定方法やその他の指定方法はKubeJSでの指定に倣って作成してください」 / 「JSONも同じ書き方に揃える」):
 * the published file format of {@code research_node} and {@code research_tree}, and its translation to
 * the internal shape the codecs ({@code ResearchNode.CODEC}, {@code ResearchTree.CODEC}) decode.
 *
 * <p>The file format is what a KubeJS script writes too ({@code ResearchLibEvents.define}) - the
 * builders there produce exactly this JSON. Pure Gson, no Minecraft classes, so it is unit-testable.</p>
 *
 * <pre>{@code
 * {
 *   "tree": "mypack:my_tree", "name": "Blast Furnace", "description": "...", "icon": "minecraft:blast_furnace",
 *   "requires": ["mypack:basics"],
 *   "cost": { "packs": ["research_lib:primitive_pack"], "seconds": 10, "times": 5 },
 *   "locks": {
 *     "recipes": ["minecraft:blast_furnace", { "output": "#minecraft:beds" }, { "type": "minecraft:smoking" }],
 *     "items": ["#forge:ingots/netherite"], "blocks": ["minecraft:beacon"], "hide_from_jei": false,
 *     "actions": ["research_lib:elytra_flight"],
 *     "brewing": [{ "ingredient": "minecraft:golden_carrot", "input": "minecraft:awkward", "output": "minecraft:night_vision" }]
 *   },
 *   "events": ["open_gate"],
 *   "sort": 0, "silent": false, "tags": ["early"]
 * }
 * }</pre>
 *
 * A file that still has the internal {@code display} object is passed through unchanged.
 */
public final class NodeFormat {

    private static final String NS = "research_lib:";

    /** File format -> internal codec shape. An internal-shaped object is returned as-is. */
    public static JsonElement toInternal(JsonElement element) {
        if (!element.isJsonObject()) {
            return element;
        }
        JsonObject in = element.getAsJsonObject();
        if (in.has("display")) {
            return in;
        }
        JsonObject out = new JsonObject();
        JsonObject display = new JsonObject();
        copy(in, "name", display, "title");
        copy(in, "description", display, "description");
        display.add("icon", in.has("icon") ? in.get("icon") : new JsonPrimitive("minecraft:book"));
        copy(in, "tree", display, "category");
        copy(in, "sort", display, "sort_hint");
        copy(in, "silent", display, "silent");
        out.add("display", display);

        copy(in, "requires", out, "prerequisites");
        if (in.has("cost")) {
            out.add("science_pack_cost", costToInternal(in.get("cost")));
        }
        copy(in, "levels", out, "levels");
        if (in.has("trigger") && in.get("trigger").isJsonObject()) {
            JsonObject trigger = in.getAsJsonObject("trigger").deepCopy();
            if (trigger.has("type")) {
                trigger.addProperty("type", withNamespace(trigger.get("type").getAsString()));
            }
            out.add("trigger", trigger);
        }
        JsonArray unlocks = new JsonArray();
        for (JsonElement name : list(in.get("events"))) {
            JsonObject data = new JsonObject();
            data.add("event", name);
            JsonObject effect = new JsonObject();
            effect.addProperty("type", NS + "fire_event");
            effect.add("data", data);
            unlocks.add(effect);
        }
        for (JsonElement effect : list(in.get("effects"))) {
            unlocks.add(effect);
        }
        if (!unlocks.isEmpty()) {
            out.add("unlocks", unlocks);
        }
        if (in.has("locks")) {
            out.add("locks", locksToInternal(in.get("locks")));
        }
        if (in.has("reveals")) {
            out.add("reveals", locksToInternal(in.get("reveals")));
        }
        copy(in, "tags", out, "tags");
        copy(in, "position", out, "position");
        return out;
    }

    /** Internal codec shape -> file format (what the in-game editor writes). */
    public static JsonObject toFile(JsonObject in) {
        if (!in.has("display")) {
            return in.deepCopy();
        }
        JsonObject out = new JsonObject();
        JsonObject display = in.getAsJsonObject("display");
        copy(display, "category", out, "tree");
        copy(display, "title", out, "name");
        copy(display, "description", out, "description");
        copy(display, "icon", out, "icon");
        copy(in, "prerequisites", out, "requires");
        if (in.has("science_pack_cost")) {
            out.add("cost", costToFile(in.getAsJsonObject("science_pack_cost")));
        }
        copy(in, "levels", out, "levels");
        if (in.has("trigger") && in.get("trigger").isJsonObject()) {
            JsonObject trigger = in.getAsJsonObject("trigger").deepCopy();
            if (trigger.has("type")) {
                trigger.addProperty("type", shortType(trigger.get("type").getAsString()));
            }
            out.add("trigger", trigger);
        }
        if (in.has("locks")) {
            out.add("locks", locksToFile(in.getAsJsonArray("locks")));
        }
        if (in.has("reveals")) {
            out.add("reveals", locksToFile(in.getAsJsonArray("reveals")));
        }
        JsonArray events = new JsonArray();
        JsonArray effects = new JsonArray();
        for (JsonElement effect : list(in.get("unlocks"))) {
            String name = eventName(effect);
            if (name != null) {
                events.add(name);
            } else {
                effects.add(effect);
            }
        }
        if (!events.isEmpty()) {
            out.add("events", events);
        }
        if (!effects.isEmpty()) {
            out.add("effects", effects);
        }
        copy(display, "sort_hint", out, "sort");
        copy(display, "silent", out, "silent");
        copy(in, "tags", out, "tags");
        copy(in, "position", out, "position");
        return out;
    }

    /** {@code research_tree}: file format ({@code name}, {@code enabled}) -> internal ({@code display_name}, {@code default_enabled}). */
    public static JsonElement treeToInternal(JsonElement element) {
        if (!element.isJsonObject() || element.getAsJsonObject().has("display_name")) {
            return element;
        }
        JsonObject in = element.getAsJsonObject();
        JsonObject out = new JsonObject();
        copy(in, "name", out, "display_name");
        out.add("icon", in.has("icon") ? in.get("icon") : new JsonPrimitive("minecraft:book"));
        copy(in, "enabled", out, "default_enabled");
        copy(in, "dependencies", out, "dependencies");
        return out;
    }

    /** {@code research_tree}: internal -> file format. */
    public static JsonObject treeToFile(JsonObject in) {
        if (!in.has("display_name")) {
            return in.deepCopy();
        }
        JsonObject out = new JsonObject();
        copy(in, "display_name", out, "name");
        copy(in, "icon", out, "icon");
        copy(in, "default_enabled", out, "enabled");
        copy(in, "dependencies", out, "dependencies");
        return out;
    }

    // ------------------------------------------------------------------ cost

    private static JsonObject costToInternal(JsonElement cost) {
        JsonObject c = cost.getAsJsonObject();
        JsonObject out = new JsonObject();
        out.add("packs", c.has("packs") ? asArray(c.get("packs")) : new JsonArray());
        if (c.has("ticks")) {
            out.add("processing_ticks", c.get("ticks"));
        } else if (c.has("seconds")) {
            out.addProperty("processing_ticks", Math.round(c.get("seconds").getAsDouble() * 20));
        }
        copy(c, "times", out, "times");
        return out;
    }

    private static JsonObject costToFile(JsonObject sc) {
        JsonObject out = new JsonObject();
        copy(sc, "packs", out, "packs");
        if (sc.has("processing_ticks")) {
            int ticks = sc.get("processing_ticks").getAsInt();
            if (ticks % 20 == 0) {
                out.addProperty("seconds", ticks / 20);
            } else {
                out.addProperty("ticks", ticks);
            }
        }
        copy(sc, "times", out, "times");
        return out;
    }

    // ------------------------------------------------------------------ locks

    private static JsonArray locksToInternal(JsonElement locksElement) {
        if (locksElement.isJsonArray()) {
            return locksElement.getAsJsonArray(); // already the internal list
        }
        JsonObject set = locksElement.getAsJsonObject();
        JsonArray out = new JsonArray();
        JsonArray plainRecipes = new JsonArray();
        JsonArray recipeTypes = new JsonArray();
        for (JsonElement entry : list(set.get("recipes"))) {
            if (entry.isJsonPrimitive() && isPlainId(entry.getAsString())) {
                plainRecipes.add(entry);
            } else if (entry.isJsonObject() && entry.getAsJsonObject().size() == 1 && entry.getAsJsonObject().has("type")
                    && entry.getAsJsonObject().get("type").isJsonPrimitive()) {
                recipeTypes.add(entry.getAsJsonObject().get("type"));
            } else if (entry.isJsonObject() && entry.getAsJsonObject().size() == 1 && entry.getAsJsonObject().has("lock_group")) {
                JsonObject lock = new JsonObject();
                lock.addProperty("type", NS + "recipe");
                lock.add("group", entry.getAsJsonObject().get("lock_group"));
                out.add(lock);
            } else {
                JsonObject lock = new JsonObject();
                lock.addProperty("type", NS + "recipe");
                lock.add("filter", entry);
                out.add(lock);
            }
        }
        if (!plainRecipes.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", NS + "recipe");
            lock.add("recipes", plainRecipes);
            out.add(lock);
        }
        if (!recipeTypes.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", NS + "recipe_type");
            lock.add("recipe_types", recipeTypes);
            out.add(lock);
        }
        JsonArray items = asArray(set.get("items"));
        JsonArray blocks = asArray(set.get("blocks"));
        if (!items.isEmpty() || !blocks.isEmpty()) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", NS + "element");
            if (!items.isEmpty()) {
                lock.add("items", items);
            }
            if (!blocks.isEmpty()) {
                lock.add("blocks", blocks);
            }
            if (set.has("hide_from_jei") && set.get("hide_from_jei").getAsBoolean()) {
                lock.addProperty("hide_from_jei", true);
            }
            out.add(lock);
        }
        for (JsonElement action : list(set.get("actions"))) {
            JsonObject lock = new JsonObject();
            lock.addProperty("type", NS + "action");
            lock.addProperty("action", withNamespace(action.getAsString()));
            out.add(lock);
        }
        for (JsonElement brew : list(set.get("brewing"))) {
            JsonObject b = brew.isJsonObject() ? brew.getAsJsonObject() : ingredientOnly(brew);
            JsonObject lock = new JsonObject();
            lock.addProperty("type", NS + "brewing");
            copy(b, "ingredient", lock, "ingredient");
            copy(b, "input", lock, "base_potion");
            copy(b, "output", lock, "result_potion");
            out.add(lock);
        }
        for (JsonElement custom : list(set.get("custom"))) {
            out.add(custom);
        }
        return out;
    }

    private static JsonObject locksToFile(JsonArray locks) {
        JsonObject set = new JsonObject();
        JsonArray recipes = new JsonArray();
        JsonArray items = new JsonArray();
        JsonArray blocks = new JsonArray();
        JsonArray actions = new JsonArray();
        JsonArray brewing = new JsonArray();
        JsonArray custom = new JsonArray();
        boolean hide = false;
        boolean elementSeen = false;
        for (JsonElement el : locks) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject lock = el.getAsJsonObject();
            String type = lock.has("type") ? lock.get("type").getAsString() : "";
            switch (type) {
                case NS + "recipe" -> {
                    if (lock.has("recipes")) {
                        lock.getAsJsonArray("recipes").forEach(recipes::add);
                    } else if (lock.has("group")) {
                        JsonObject g = new JsonObject();
                        g.add("lock_group", lock.get("group"));
                        recipes.add(g);
                    } else if (lock.has("filter")) {
                        recipes.add(lock.get("filter"));
                    } else {
                        custom.add(lock);
                    }
                }
                case NS + "recipe_type" -> {
                    for (JsonElement t : list(lock.get("recipe_types"))) {
                        JsonObject o = new JsonObject();
                        o.add("type", t);
                        recipes.add(o);
                    }
                }
                case NS + "element" -> {
                    boolean thisHide = lock.has("hide_from_jei") && lock.get("hide_from_jei").getAsBoolean();
                    if (elementSeen && thisHide != hide) {
                        custom.add(lock); // two element locks that disagree on hide_from_jei: keep the second as-is
                        continue;
                    }
                    elementSeen = true;
                    hide = thisHide;
                    list(lock.get("items")).forEach(items::add);
                    list(lock.get("blocks")).forEach(blocks::add);
                }
                case NS + "action" -> actions.add(lock.get("action"));
                case NS + "brewing" -> {
                    JsonObject b = new JsonObject();
                    copy(lock, "ingredient", b, "ingredient");
                    copy(lock, "base_potion", b, "input");
                    copy(lock, "result_potion", b, "output");
                    brewing.add(b);
                }
                default -> custom.add(lock);
            }
        }
        putIfNotEmpty(set, "recipes", recipes);
        putIfNotEmpty(set, "items", items);
        putIfNotEmpty(set, "blocks", blocks);
        if (hide) {
            set.addProperty("hide_from_jei", true);
        }
        putIfNotEmpty(set, "actions", actions);
        putIfNotEmpty(set, "brewing", brewing);
        putIfNotEmpty(set, "custom", custom);
        return set;
    }

    // ------------------------------------------------------------------ helpers

    /** The name of a {@code research_lib:fire_event} whose {@code data} is exactly {@code {"event": name}}, else null. */
    public static String eventName(JsonElement effect) {
        if (!effect.isJsonObject()) {
            return null;
        }
        JsonObject e = effect.getAsJsonObject();
        if (!e.has("type") || !(NS + "fire_event").equals(withNamespace(e.get("type").getAsString()))
                || !e.has("data") || !e.get("data").isJsonObject()) {
            return null;
        }
        JsonObject data = e.getAsJsonObject("data");
        if (data.size() != 1 || !data.has("event") || !data.get("event").isJsonPrimitive()) {
            return null;
        }
        return data.get("event").getAsString();
    }

    private static boolean isPlainId(String s) {
        return !s.isEmpty() && !s.startsWith("/") && !s.equals("*") && s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    /** A bare name ({@code craft_item}) is a ResearchLib id; anything with a namespace is kept. */
    private static String withNamespace(String id) {
        return id.contains(":") ? id : NS + id;
    }

    private static String shortType(String id) {
        return id.startsWith(NS) ? id.substring(NS.length()) : id;
    }

    private static JsonObject ingredientOnly(JsonElement ingredient) {
        JsonObject o = new JsonObject();
        o.add("ingredient", ingredient);
        return o;
    }

    private static Iterable<JsonElement> list(JsonElement element) {
        return asArray(element);
    }

    private static JsonArray asArray(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return new JsonArray();
        }
        if (element.isJsonArray()) {
            return element.getAsJsonArray();
        }
        JsonArray single = new JsonArray();
        single.add(element);
        return single;
    }

    private static void copy(JsonObject from, String fromKey, JsonObject to, String toKey) {
        if (from.has(fromKey) && !from.get(fromKey).isJsonNull()) {
            to.add(toKey, from.get(fromKey).deepCopy());
        }
    }

    private static void putIfNotEmpty(JsonObject obj, String key, JsonArray value) {
        if (!value.isEmpty()) {
            obj.add(key, value);
        }
    }

    /** Used by the KubeJS bridge to check every key of a builder's object is known (typo guard). */
    public static final java.util.Set<String> NODE_KEYS = java.util.Set.of(
            "tree", "name", "description", "icon", "sort", "silent", "tags", "position", "requires", "cost",
            "levels", "trigger", "locks", "reveals", "events", "effects", "conditions");

    /** Unknown top-level keys of a file-format node (a typo such as {@code "lock"} is otherwise silently ignored). */
    public static java.util.List<String> unknownKeys(JsonObject node) {
        if (node.has("display")) {
            // §102 (2026-12-07): the legacy currency cost was removed; an old internal-shape file's
            // "cost" list is ignored, so say so instead of dropping it silently.
            return node.has("cost") ? java.util.List.of("cost") : java.util.List.of();
        }
        java.util.List<String> unknown = new java.util.ArrayList<>();
        for (Map.Entry<String, JsonElement> e : node.entrySet()) {
            if (!NODE_KEYS.contains(e.getKey())) {
                unknown.add(e.getKey());
            }
        }
        return unknown;
    }

    private NodeFormat() {
    }
}
