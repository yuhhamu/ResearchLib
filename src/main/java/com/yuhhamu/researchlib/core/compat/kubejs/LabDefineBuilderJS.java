package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.typings.Info;

@Info("Changes a research lab (ResearchLibEvents.define). Only the values you set are changed.")
public class LabDefineBuilderJS {

    final JsonObject json = new JsonObject();

    @Info("Number of module slots.")
    public LabDefineBuilderJS moduleSlots(int count) {
        json.addProperty("module_slots", count);
        return this;
    }

    @Info("Highest module tier (kept for compatibility; every module fits every lab).")
    public LabDefineBuilderJS maxModuleTier(int tier) {
        json.addProperty("max_module_tier", tier);
        return this;
    }

    @Info("Highest science pack tier this lab accepts.")
    public LabDefineBuilderJS maxPackTier(int tier) {
        json.addProperty("max_input_science_pack_tier", tier);
        return this;
    }

    @Info("FE used per tick while researching.")
    public LabDefineBuilderJS powerUsage(long fePerTick) {
        json.addProperty("base_power_usage_per_tick", fePerTick);
        return this;
    }

    @Info("FE the lab can store.")
    public LabDefineBuilderJS powerCapacity(long fe) {
        json.addProperty("power_capacity", fe);
        return this;
    }

    @Info("Redstone fuel: FE made per tick, and ticks one redstone dust lasts.")
    public LabDefineBuilderJS redstoneFuel(long fePerTick, int burnTicks) {
        json.addProperty("redstone_fe_per_tick", fePerTick);
        json.addProperty("redstone_burn_ticks", burnTicks);
        return this;
    }

    @Info("Pack slots: 'dedicated' (one slot per pack), or a list of pack ids and 'generic'.")
    public LabDefineBuilderJS packSlots(Object layout) {
        json.add("pack_slots", PackSlotsArg.of(layout));
        return this;
    }

    @Info("Pack slots: packSlots('generic', 6) gives 6 slots that take any pack this lab accepts.")
    public LabDefineBuilderJS packSlots(String mode, int count) {
        json.add("pack_slots", PackSlotsArg.of(mode, count));
        return this;
    }
}
