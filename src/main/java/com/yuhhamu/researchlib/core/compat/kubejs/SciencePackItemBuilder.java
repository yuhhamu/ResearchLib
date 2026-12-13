package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import com.yuhhamu.researchlib.item.SciencePackItem;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

@Info("A science pack item; also registers a science pack with the same id (StartupEvents.registry('item', e => e.create(id, 'research_lib:science_pack'))).")
public class SciencePackItemBuilder extends ItemBuilder {

    private int tier = 1;
    private String tree;

    public SciencePackItemBuilder(ResourceLocation id) {
        super(id);
    }

    @Info("Pack tier: a lab takes packs up to its maxPackTier (default 1).")
    public SciencePackItemBuilder tier(int tier) {
        this.tier = tier;
        return this;
    }

    @Info("Research tree this pack belongs to (optional).")
    public SciencePackItemBuilder tree(String treeId) {
        this.tree = treeId;
        return this;
    }

    @Override
    public Item createObject() {
        JsonObject json = new JsonObject();
        json.addProperty("input", id.toString());
        json.addProperty("tier", tier);
        if (tree != null) {
            json.addProperty("tree", tree);
        }
        ScriptedContent.putConversion(id, json);
        return new SciencePackItem(createItemProperties());
    }
}
