package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.typings.Param;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/** §96: {@code event.tree(id)} - builds a {@code research_tree} in the published file format. */
@Info("Builds one research tree (ResearchLibEvents.define). Every method returns the builder.")
public class TreeBuilderJS {

    private final ResourceLocation id;
    private final JsonObject json = new JsonObject();

    TreeBuilderJS(ResourceLocation id) {
        this.id = id;
        json.addProperty("name", id.toString());
        json.addProperty("icon", "minecraft:book");
    }

    @Info("The tree id.")
    public String getId() {
        return id.toString();
    }

    /** Display name (text or a translation key). */
    @Info("Display name: text or a translation key.")
    public TreeBuilderJS name(String name) {
        json.addProperty("name", name);
        return this;
    }

    /** KubeJS-style alias of {@link #name}. */
    @Info("Display name: text or a translation key (alias of name).")
    public TreeBuilderJS displayName(String name) {
        return name(name);
    }

    @Info("Item shown on the tree tab.")
    public TreeBuilderJS icon(String item) {
        json.addProperty("icon", item);
        return this;
    }

    /** Whether a new world enables this tree (default true). */
    @Info("Whether a new world enables this tree (default true).")
    public TreeBuilderJS enabled(boolean enabled) {
        json.addProperty("enabled", enabled);
        return this;
    }

    /** Other trees whose nodes this tree's nodes may use as prerequisites. */
    @Info(value = "Other trees whose nodes this tree's nodes may use as prerequisites.", params = {@Param(name = "treeIds", value = "One tree id or a list")})
    public TreeBuilderJS dependencies(Object treeIds) {
        json.add("dependencies", Json.array(treeIds));
        return this;
    }

    JsonObject json() {
        return json.deepCopy();
    }
}
