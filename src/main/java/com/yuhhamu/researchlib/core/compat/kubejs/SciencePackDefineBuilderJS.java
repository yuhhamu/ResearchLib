package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.typings.Info;

@Info("Defines or changes a science pack (ResearchLibEvents.define). Only the values you set are changed.")
public class SciencePackDefineBuilderJS {

    final JsonObject json = new JsonObject();

    @Info("The item (or '#tag') used as this pack. A new pack without item() uses the item with the pack's id.")
    public SciencePackDefineBuilderJS item(String item) {
        json.addProperty("input", item);
        return this;
    }

    @Info("Pack tier: a lab takes packs up to its maxPackTier.")
    public SciencePackDefineBuilderJS tier(int tier) {
        json.addProperty("tier", tier);
        return this;
    }

    @Info("Research tree this pack belongs to (optional).")
    public SciencePackDefineBuilderJS tree(String treeId) {
        json.addProperty("tree", treeId);
        return this;
    }
}
