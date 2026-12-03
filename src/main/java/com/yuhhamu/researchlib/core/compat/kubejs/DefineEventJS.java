package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.spec.ScriptDefinitions;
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

    ScriptDefinitions.Result result() {
        Map<ResourceLocation, JsonElement> nodeJson = new LinkedHashMap<>();
        nodes.forEach((id, b) -> nodeJson.put(id, b.json()));
        Map<ResourceLocation, JsonElement> treeJson = new LinkedHashMap<>();
        trees.forEach((id, b) -> treeJson.put(id, b.json()));
        return new ScriptDefinitions.Result(Map.copyOf(nodeJson), Map.copyOf(treeJson), Set.copyOf(removedNodes), Set.copyOf(removedTrees));
    }
}
