package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.typings.Info;

@Info("Changes a research bench (ResearchLibEvents.define). Only the values you set are changed.")
public class BenchDefineBuilderJS {

    final JsonObject json = new JsonObject();

    @Info("Science packs (pack ids) this bench accepts.")
    public BenchDefineBuilderJS packs(Object packIds) {
        json.add("accepted_conversions", Json.array(packIds));
        json.remove("accepted_conversion");
        return this;
    }

    @Info("Pack slots: 'dedicated' (one slot per pack), or a list of pack ids and 'generic'.")
    public BenchDefineBuilderJS packSlots(Object layout) {
        json.add("pack_slots", PackSlotsArg.of(layout));
        return this;
    }

    @Info("Pack slots: packSlots('generic', 2) gives 2 slots that take any pack this bench accepts.")
    public BenchDefineBuilderJS packSlots(String mode, int count) {
        json.add("pack_slots", PackSlotsArg.of(mode, count));
        return this;
    }
}
