package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
import com.yuhhamu.researchlib.block.MachineIds;
import dev.latvian.mods.kubejs.event.EventJS;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * §96 (2026-12-03): {@code ResearchLibEvents.define(event => { ... })} - research trees and nodes in a
 * KubeJS server script, no datapack needed. Every builder writes the same JSON a datapack file would
 * ({@code core.spec.NodeFormat}), so both go through one loader. Runs on every data reload
 * ({@code /reload} re-runs it).
 *
 * <pre>{@code
 * ResearchLibEvents.define(event => {
 *   event.tree('mypack:my_tree').name('My Tree').icon('minecraft:book')
 *   event.node('mypack:blast_furnace')
 *     .tree('mypack:my_tree').name('Blast Furnace').icon('minecraft:blast_furnace')
 *     .cost('research_lib:primitive_pack', 10, 5)
 *     .lockRecipes({ output: 'minecraft:blast_furnace' })
 *   event.remove('otherpack:some_node')
 * })
 * }</pre>
 */
@Info("Defines research trees and nodes from a server script. Runs on every data reload.")
public class DefineEventJS extends EventJS {

    private final Map<ResourceLocation, NodeBuilderJS> nodes = new LinkedHashMap<>();
    private final Map<ResourceLocation, TreeBuilderJS> trees = new LinkedHashMap<>();
    private final Set<ResourceLocation> removedNodes = new LinkedHashSet<>();
    private final Set<ResourceLocation> removedTrees = new LinkedHashSet<>();
    private final Map<ResourceLocation, LabDefineBuilderJS> labs = new LinkedHashMap<>();
    private final Map<ResourceLocation, BenchDefineBuilderJS> benches = new LinkedHashMap<>();
    private final Map<ResourceLocation, SciencePackDefineBuilderJS> packs = new LinkedHashMap<>();

    /** Starts (or continues) a research tree. A tree with the id of a datapack tree replaces it. */
    @Info("Starts or continues a research tree. A tree with the id of a datapack tree replaces it.")
    public TreeBuilderJS tree(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        removedTrees.remove(rl);
        return trees.computeIfAbsent(rl, TreeBuilderJS::new);
    }

    /** Starts (or continues) a research node. A node with the id of a datapack node replaces it. */
    @Info("Starts or continues a research node. A node with the id of a datapack node replaces it.")
    public NodeBuilderJS node(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        removedNodes.remove(rl);
        return nodes.computeIfAbsent(rl, NodeBuilderJS::new);
    }

    /** Removes a node defined by a datapack (or earlier in a script). */
    @Info("Removes a node defined by a datapack or earlier in a script.")
    public void remove(String nodeId) {
        ResourceLocation rl = new ResourceLocation(nodeId);
        nodes.remove(rl);
        removedNodes.add(rl);
    }

    /** Removes a tree defined by a datapack (or earlier in a script). */
    @Info("Removes a tree defined by a datapack or earlier in a script.")
    public void removeTree(String treeId) {
        ResourceLocation rl = new ResourceLocation(treeId);
        trees.remove(rl);
        removedTrees.add(rl);
    }

    @Info("Changes a research lab. Takes the lab block's id (or its research_lab_tier id); only the values you set change.")
    public LabDefineBuilderJS lab(String id) {
        return labs.computeIfAbsent(MachineIds.labTier(new ResourceLocation(id)), k -> new LabDefineBuilderJS());
    }

    @Info("Changes a research bench. Takes the bench block's id (or its research_bench id); only the values you set change.")
    public BenchDefineBuilderJS bench(String id) {
        return benches.computeIfAbsent(MachineIds.bench(new ResourceLocation(id)), k -> new BenchDefineBuilderJS());
    }

    @Info("Defines or changes a science pack (research_conversion id). Only the values you set change.")
    public SciencePackDefineBuilderJS sciencePack(String id) {
        return packs.computeIfAbsent(new ResourceLocation(id), k -> new SciencePackDefineBuilderJS());
    }

    ScriptDefinitions.Result result() {
        Map<ResourceLocation, JsonElement> nodeJson = new LinkedHashMap<>();
        nodes.forEach((id, b) -> nodeJson.put(id, b.json()));
        Map<ResourceLocation, JsonElement> treeJson = new LinkedHashMap<>();
        trees.forEach((id, b) -> treeJson.put(id, b.json()));
        Map<ResourceLocation, JsonElement> labJson = new LinkedHashMap<>();
        labs.forEach((id, b) -> labJson.put(id, b.json.deepCopy()));
        Map<ResourceLocation, JsonElement> benchJson = new LinkedHashMap<>();
        benches.forEach((id, b) -> benchJson.put(id, b.json.deepCopy()));
        Map<ResourceLocation, JsonElement> packJson = new LinkedHashMap<>();
        packs.forEach((id, b) -> packJson.put(id, b.json.deepCopy()));
        return new ScriptDefinitions.Result(Map.copyOf(nodeJson), Map.copyOf(treeJson), Set.copyOf(removedNodes), Set.copyOf(removedTrees),
                Map.copyOf(labJson), Map.copyOf(benchJson), Map.copyOf(packJson));
    }
}
