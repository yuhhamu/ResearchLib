package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.block.ResearchLabBlock;
import com.yuhhamu.researchlib.core.spec.ScriptedContent;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

@Info("A research lab (StartupEvents.registry('block', e => e.create(id, 'research_lib:lab'))).")
public class LabBlockBuilder extends MachineBlockBuilder {

    private int moduleSlots = 2;
    private int maxModuleTier = 1;
    private int maxPackTier = 5;
    private long powerUsage = 20L;
    private long powerCapacity = 10000L;
    private long redstoneFePerTick = 20L;
    private int redstoneBurnTicks = 200;

    public LabBlockBuilder(ResourceLocation id) {
        super(id);
        hardness = 3.5F;
        resistance = 3.5F;
    }

    @Info("Number of module slots (default 2).")
    public LabBlockBuilder moduleSlots(int count) {
        this.moduleSlots = count;
        return this;
    }

    @Info("Highest module tier (kept for compatibility; every module fits every lab).")
    public LabBlockBuilder maxModuleTier(int tier) {
        this.maxModuleTier = tier;
        return this;
    }

    @Info("Highest science pack tier this lab accepts (default 5).")
    public LabBlockBuilder maxPackTier(int tier) {
        this.maxPackTier = tier;
        return this;
    }

    @Info("FE used per tick while researching (default 20).")
    public LabBlockBuilder powerUsage(long fePerTick) {
        this.powerUsage = fePerTick;
        return this;
    }

    @Info("FE the lab can store (default 10000).")
    public LabBlockBuilder powerCapacity(long fe) {
        this.powerCapacity = fe;
        return this;
    }

    @Info("Redstone fuel: FE made per tick and ticks one redstone dust lasts (default 20, 200).")
    public LabBlockBuilder redstoneFuel(long fePerTick, int burnTicks) {
        this.redstoneFePerTick = fePerTick;
        this.redstoneBurnTicks = burnTicks;
        return this;
    }

    @Override
    public Block createObject() {
        JsonObject json = new JsonObject();
        json.addProperty("block", id.toString());
        json.addProperty("module_slots", moduleSlots);
        json.addProperty("max_module_tier", maxModuleTier);
        json.addProperty("base_power_usage_per_tick", powerUsage);
        json.addProperty("power_capacity", powerCapacity);
        json.addProperty("max_input_science_pack_tier", maxPackTier);
        json.addProperty("redstone_fe_per_tick", redstoneFePerTick);
        json.addProperty("redstone_burn_ticks", redstoneBurnTicks);
        if (packSlotsJson != null) {
            json.add("pack_slots", packSlotsJson);
        }
        ScriptedContent.putLabTier(id, json);
        return ResearchLabBlock.scripted(machineProperties(), id, buildSpec());
    }
}
