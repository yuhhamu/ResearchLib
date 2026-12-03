package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.util.JsonIO;

/** §96: JS value -> JSON for the builders (a single value or a JS array both become a JSON array). */
final class Json {

    static JsonElement of(Object value) {
        JsonElement json = JsonIO.of(value);
        if (json == null) {
            throw new IllegalArgumentException("value is null");
        }
        return json;
    }

    static JsonArray array(Object value) {
        JsonElement json = of(value);
        if (json.isJsonArray()) {
            return json.getAsJsonArray();
        }
        JsonArray array = new JsonArray();
        array.add(json);
        return array;
    }

    static JsonObject object(JsonObject parent, String key) {
        if (!parent.has(key) || !parent.get(key).isJsonObject()) {
            parent.add(key, new JsonObject());
        }
        return parent.getAsJsonObject(key);
    }

    static JsonArray arrayIn(JsonObject parent, String key) {
        if (!parent.has(key) || !parent.get(key).isJsonArray()) {
            parent.add(key, new JsonArray());
        }
        return parent.getAsJsonArray(key);
    }

    private Json() {
    }
}
