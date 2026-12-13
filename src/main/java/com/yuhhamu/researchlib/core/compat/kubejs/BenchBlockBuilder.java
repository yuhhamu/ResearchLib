package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.block.ResearchBenchBlock;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

@Info("A research bench, researched by hand (StartupEvents.registry('block', e => e.create(id, 'research_lib:bench'))).")
public class BenchBlockBuilder extends MachineBlockBuilder {

    private JsonArray packs;

    public BenchBlockBuilder(ResourceLocation id) {
        super(id);
        hardness = 2.5F;
        resistance = 2.5F;
    }

    @Info("Science packs (pack ids) this bench accepts, e.g. ['research_lib:primitive_pack', 'mypack:alien_pack'].")
    public BenchBlockBuilder packs(Object packIds) {
        this.packs = Json.array(packIds);
        return this;
    }

    @Override
    public Block createObject() {
        JsonObject json = new JsonObject();
        json.addProperty("block", id.toString());
        JsonArray accepted = packs;
        if (accepted == null || accepted.isEmpty()) {
            accepted = new JsonArray();
            accepted.add("research_lib:primitive_pack");
        }
        json.add("accepted_conversions", accepted);
        if (packSlotsJson != null) {
            json.add("pack_slots", packSlotsJson);
        }
        ScriptedContent.putBench(id, json);
        return ResearchBenchBlock.scripted(machineProperties(), id, buildSpec());
    }
}
