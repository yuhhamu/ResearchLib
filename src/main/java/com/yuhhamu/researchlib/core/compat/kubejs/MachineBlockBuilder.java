package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.block.MachineSpec;
import com.yuhhamu.researchlib.core.gui.GuiLayouts;
import dev.latvian.mods.kubejs.block.BlockBuilder;
import dev.latvian.mods.kubejs.client.VariantBlockStateGenerator;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.generator.DataJsonGenerator;
import dev.latvian.mods.kubejs.client.ModelGenerator;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public abstract class MachineBlockBuilder extends BlockBuilder {

    private static final String[] FACINGS = {"north", "east", "south", "west"};

    protected final List<Vec3i> parts = new ArrayList<>(List.of(Vec3i.ZERO));
    protected final Map<Integer, String> partModels = new HashMap<>();
    protected final Map<Integer, String> partActiveModels = new HashMap<>();
    protected final Map<Integer, List<AABB>> partBoxes = new HashMap<>();
    protected final Set<Integer> ports = new LinkedHashSet<>();
    private final List<int[]> pendingPorts = new ArrayList<>();
    protected JsonElement packSlotsJson;
    private String itemModel;

    protected MachineBlockBuilder(ResourceLocation id) {
        super(id);
        texture("side", id.getNamespace() + ":block/" + id.getPath());
        texture("front", id.getNamespace() + ":block/" + id.getPath() + "_front");
    }

    @Override
    public MachineBlockBuilder textureAll(String tex) {
        super.textureAll(tex);
        texture("side", tex);
        texture("front", tex);
        return this;
    }

    @Info("Blocks of a machine bigger than one block: [right, up, back] from the block you place, e.g. [[0,0,0],[1,0,0]] for two blocks side by side. The first entry must be [0,0,0].")
    public MachineBlockBuilder parts(int[][] offsets) {
        parts.clear();
        for (int[] o : offsets) {
            if (o.length != 3) {
                throw new IllegalArgumentException("each part is [right, up, back]");
            }
            parts.add(new Vec3i(o[0], o[1], o[2]));
        }
        if (parts.isEmpty() || !parts.get(0).equals(Vec3i.ZERO)) {
            throw new IllegalArgumentException("the first part must be [0, 0, 0]");
        }
        return this;
    }

    @Info("Model of one part (block models face north: the part to the right of the front is at -X).")
    public MachineBlockBuilder partModel(int[] part, String model) {
        partModels.put(indexOf(part), model);
        return this;
    }

    @Info("Model of one part, and the model it uses while researching.")
    public MachineBlockBuilder partModel(int[] part, String model, String activeModel) {
        int i = indexOf(part);
        partModels.put(i, model);
        partActiveModels.put(i, activeModel);
        return this;
    }

    @Info("Adds a collision box to one part, in pixels 0..16, as seen facing north.")
    public MachineBlockBuilder partBox(int[] part, double x0, double y0, double z0, double x1, double y1, double z1) {
        partBoxes.computeIfAbsent(indexOf(part), k -> new ArrayList<>())
                .add(new AABB(x0 / 16D, y0 / 16D, z0 / 16D, x1 / 16D, y1 / 16D, z1 / 16D));
        return this;
    }

    @Info("Parts that hoppers, pipes and cables can use (default: every part).")
    public MachineBlockBuilder ports(int[][] partOffsets) {
        pendingPorts.clear();
        for (int[] o : partOffsets) {
            pendingPorts.add(o.clone());
        }
        return this;
    }

    @Info("Pack slots: 'dedicated' (one slot per pack), or a list of pack ids and 'generic'.")
    public MachineBlockBuilder packSlots(Object layout) {
        packSlotsJson = PackSlotsArg.of(layout);
        return this;
    }

    @Info("Pack slots: packSlots('generic', 6) gives 6 slots that take any pack the machine accepts.")
    public MachineBlockBuilder packSlots(String mode, int count) {
        packSlotsJson = PackSlotsArg.of(mode, count);
        return this;
    }

    @Info("Model of the machine's item (default: the model of the first part).")
    public MachineBlockBuilder itemModel(String model) {
        this.itemModel = model;
        return this;
    }

    @Info("Changes this machine's GUI layout.")
    public MachineBlockBuilder gui(Consumer<GuiLayoutBuilderJS> layout) {
        layout.accept(new GuiLayoutBuilderJS(GuiLayouts.edit(id)));
        return this;
    }

    private int indexOf(int[] part) {
        Vec3i v = new Vec3i(part[0], part[1], part[2]);
        int i = parts.indexOf(v);
        if (i < 0) {
            throw new IllegalArgumentException("part " + v.toShortString() + " is not in parts(...) - call parts(...) first");
        }
        return i;
    }

    protected MachineSpec buildSpec() {
        if (blockEntityInfo != null) {
            throw new IllegalStateException(id + ": research labs and benches have their own block entity - remove blockEntity(...)");
        }
        ports.clear();
        for (int[] o : pendingPorts) {
            ports.add(indexOf(o));
        }
        Map<Integer, List<AABB>> boxes = new HashMap<>(partBoxes);
        if (!customShape.isEmpty() && !boxes.containsKey(0)) {
            boxes.put(0, new ArrayList<>(customShape));
        }
        return new MachineSpec(false, parts, boxes, ports);
    }

    protected Block.Properties machineProperties() {
        Block.Properties properties = createProperties();
        properties.pushReaction(PushReaction.BLOCK);
        if (!partBoxes.isEmpty() || !customShape.isEmpty()) {
            properties.noOcclusion();
        }
        return properties;
    }

    private String baseModel() {
        return model.isEmpty() ? newID("block/", "").toString() : model;
    }

    private boolean hasActiveTexture() {
        return textures.has("front_active");
    }

    @Override
    protected void generateBlockStateJson(VariantBlockStateGenerator bs) {
        for (int f = 0; f < FACINGS.length; f++) {
            for (boolean active : new boolean[]{false, true}) {
                for (int p = 0; p < parts.size(); p++) {
                    String key = "active=" + active + ",facing=" + FACINGS[f] + (parts.size() > 1 ? ",part=" + p : "");
                    String m;
                    if (partModels.containsKey(p)) {
                        m = active && partActiveModels.containsKey(p) ? partActiveModels.get(p) : partModels.get(p);
                    } else {
                        m = active && hasActiveTexture() && model.isEmpty() ? newID("block/", "_active").toString() : baseModel();
                    }
                    int y = f * 90;
                    bs.variant(key, v -> v.model(m).y(y));
                }
            }
        }
    }

    @Override
    protected void generateBlockModelJsons(AssetJsonGenerator gen) {
        if (!model.isEmpty() || (partModels.containsKey(0) && parts.size() == partModels.size())) {
            return;
        }
        gen.blockModel(id, mg -> fillOrientable(mg, textureOf("front", newID("block/", "_front").toString())));
        if (hasActiveTexture()) {
            gen.blockModel(newID("", "_active"), mg -> fillOrientable(mg, textures.get("front_active").getAsString()));
        }
    }

    private void fillOrientable(ModelGenerator mg, String front) {
        String side = textureOf("side", newID("block/", "").toString());
        mg.texture("side", side);
        mg.texture("front", front);
        mg.texture("particle", textureOf("particle", side));
        mg.texture("top", textureOf("top", side));
        if (textures.has("bottom")) {
            mg.parent("block/orientable_with_bottom");
            mg.texture("bottom", textures.get("bottom").getAsString());
        } else {
            mg.parent("minecraft:block/orientable");
        }
    }

    private String textureOf(String name, String def) {
        return textures.has(name) ? textures.get(name).getAsString() : def;
    }

    @Override
    protected void generateItemModelJson(ModelGenerator m) {
        m.parent(itemModel != null ? itemModel : partModels.containsKey(0) ? partModels.get(0) : baseModel());
    }

    @Override
    public void generateDataJsons(DataJsonGenerator generator) {
        if (parts.size() <= 1 || lootTable != null) {
            super.generateDataJsons(generator);
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:block");
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        JsonArray entries = new JsonArray();
        JsonObject entry = new JsonObject();
        entry.addProperty("type", "minecraft:item");
        entry.addProperty("name", id.toString());
        entries.add(entry);
        pool.add("entries", entries);
        JsonArray conditions = new JsonArray();
        JsonObject explosion = new JsonObject();
        explosion.addProperty("condition", "minecraft:survives_explosion");
        conditions.add(explosion);
        JsonObject part = new JsonObject();
        part.addProperty("condition", "minecraft:block_state_property");
        part.addProperty("block", id.toString());
        JsonObject props = new JsonObject();
        props.addProperty("part", "0");
        part.add("properties", props);
        conditions.add(part);
        pool.add("conditions", conditions);
        JsonArray pools = new JsonArray();
        pools.add(pool);
        json.add("pools", pools);
        generator.json(newID("loot_tables/blocks/", ""), json);
    }
}
