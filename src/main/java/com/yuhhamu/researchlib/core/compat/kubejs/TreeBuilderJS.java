package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/** §96: {@code event.tree(id)} - builds a {@code research_tree} in the published file format. */
public class TreeBuilderJS {

    private final ResourceLocation id;
    private final JsonObject json = new JsonObject();

    TreeBuilderJS(ResourceLocation id) {
        this.id = id;
        json.addProperty("name", id.toString());
        json.addProperty("icon", "minecraft:book");
    }

    public String getId() {
        return id.toString();
    }

    /** Display name (text or a translation key). */
    public TreeBuilderJS name(String name) {
        json.addProperty("name", name);
        return this;
    }

    /** KubeJS-style alias of {@link #name}. */
    public TreeBuilderJS displayName(String name) {
        return name(name);
    }

    public TreeBuilderJS icon(String item) {
        json.addProperty("icon", item);
        return this;
    }

    /** Whether a new world enables this tree (default true). */
    public TreeBuilderJS enabled(boolean enabled) {
        json.addProperty("enabled", enabled);
        return this;
    }

    /** Other trees whose nodes this tree's nodes may use as prerequisites. */
    public TreeBuilderJS dependencies(Object treeIds) {
        json.add("dependencies", Json.array(treeIds));
        return this;
    }

    JsonObject json() {
        return json.deepCopy();
    }
}
