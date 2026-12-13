package com.yuhhamu.researchlib.core.compat.probejs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.yuhhamu.researchlib.core.compat.kubejs.BenchBlockBuilder;
import com.yuhhamu.researchlib.core.compat.kubejs.BenchDefineBuilderJS;
import com.yuhhamu.researchlib.core.compat.kubejs.DefineEventJS;
import com.yuhhamu.researchlib.core.compat.kubejs.LabBlockBuilder;
import com.yuhhamu.researchlib.core.compat.kubejs.LabDefineBuilderJS;
import com.yuhhamu.researchlib.core.compat.kubejs.MachineBlockBuilder;
import com.yuhhamu.researchlib.core.compat.kubejs.SciencePackDefineBuilderJS;
import com.yuhhamu.researchlib.core.compat.kubejs.SciencePackItemBuilder;
import com.yuhhamu.researchlib.core.compat.kubejs.NodeBuilderJS;
import com.yuhhamu.researchlib.core.compat.kubejs.ResearchLibJS;
import com.yuhhamu.researchlib.core.compat.kubejs.TreeBuilderJS;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.lock.BuiltinActions;
import com.yuhhamu.researchlib.core.lock.ResearchActionIndex;
import com.yuhhamu.researchlib.core.trigger.ResearchTriggerConditions;
import com.yuhhamu.researchlib.core.unlock.ResearchUnlockEffects;
import dev.latvian.mods.kubejs.registry.BuilderBase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * §97 (2026-12-03): the ProbeJS typings, independent of the ProbeJS version. Two parts:
 * <ul>
 *   <li>{@link #declarations()} - type aliases put in ProbeJS's {@code Special} namespace
 *       ({@code Special.ResearchLibItemSelector}, ...), built from the running server's data;</li>
 *   <li>{@link #METHODS} - the parameter names and types of the script builders.</li>
 * </ul>
 * Item / block / tag / mod / recipe-id literals come from ProbeJS's own {@code Special.Item},
 * {@code Special.ItemTag}, {@code Special.Mod}, {@code Special.RecipeId}, which both 6.x and 7.x write.
 * Every alias ends in {@code (string & {})}: any string is still accepted (ids from mods ProbeJS did
 * not see, regexes), while the literals stay as suggestions.
 */
public final class ResearchLibTypings {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    static final String ANY_STRING = "(string & {})";

    /** One parameter: its name, and its TypeScript type ({@code null} keeps ProbeJS's own). */
    public record Param(String name, String type) {
    }

    /** One method overload, matched by name and parameter count. */
    public record Method(String name, List<Param> params) {
    }

    private static String s(String name) {
        return "Special.ResearchLib" + name;
    }

    private static final String ITEM = s("ItemSelector");
    private static final String BLOCK = s("BlockSelector");
    private static final String ITEM_KIND = s("ItemLockKind");
    private static final String BLOCK_KIND = s("BlockLockKind");
    private static final String RECIPE = s("RecipeFilter");
    private static final String ACTION = s("Action");
    private static final String PACK = s("Pack");
    private static final String TREE = s("TreeId");
    private static final String NODE = s("NodeId");
    private static final String TRIGGER = s("TriggerType");
    private static final String EFFECT = s("Effect");
    private static final String POTION = s("Potion");
    private static final String PACK_SLOTS = s("PackSlots");

    private static String orList(String type) {
        return type + " | " + type + "[]";
    }

    private static Param p(String name, String type) {
        return new Param(name, type);
    }

    private static Param p(String name) {
        return new Param(name, null);
    }

    private static Method m(String name, Param... params) {
        return new Method(name, List.of(params));
    }

    private static final List<Method> MACHINE = List.of(
            m("textureAll", p("texture")),
            m("packSlots", p("layout", PACK_SLOTS)),
            m("packSlots", p("mode", "\"generic\""), p("count")),
            m("parts", p("offsets", "[number, number, number][]")),
            m("partModel", p("part", "[number, number, number]"), p("model")),
            m("partModel", p("part", "[number, number, number]"), p("model"), p("activeModel")),
            m("partBox", p("part", "[number, number, number]"), p("x0"), p("y0"), p("z0"), p("x1"), p("y1"), p("z1")),
            m("ports", p("partOffsets", "[number, number, number][]")),
            m("itemModel", p("model")),
            m("gui", p("layout")));

    private static final List<Method> LAB = Stream.concat(MACHINE.stream(), Stream.of(
            m("moduleSlots", p("count")),
            m("maxModuleTier", p("tier")),
            m("maxPackTier", p("tier")),
            m("powerUsage", p("fePerTick")),
            m("powerCapacity", p("fe")),
            m("redstoneFuel", p("fePerTick"), p("burnTicks")))).toList();

    private static final List<Method> BENCH = Stream.concat(MACHINE.stream(), Stream.of(
            m("packs", p("packIds", orList(PACK))))).toList();

    /** Builder / binding methods to retype. Methods without parameters need no entry. */
    public static final Map<Class<?>, List<Method>> METHODS = Map.ofEntries(
            Map.entry(NodeBuilderJS.class, List.of(
                    m("tree", p("treeId", TREE)),
                    m("name", p("name")),
                    m("displayName", p("name")),
                    m("description", p("text")),
                    m("icon", p("item", "Special.Item | " + ANY_STRING)),
                    m("sort", p("sort")),
                    m("tags", p("tags", "string | string[]")),
                    m("position", p("x"), p("y")),
                    m("requires", p("nodeIds", orList(NODE))),
                    m("cost", p("packs", orList(PACK)), p("seconds"), p("times")),
                    m("levels", p("levels", "{[key: string]: any}")),
                    m("trigger", p("type", TRIGGER), p("target", "Special.Item | Special.Block | " + ANY_STRING + " | {[key: string]: any}")),
                    m("lockRecipes", p("filters", RECIPE)),
                    m("lockRecipe", p("filter", RECIPE)),
                    m("lockItems", p("items", orList(ITEM))),
                    m("lockItems", p("items", orList(ITEM)), p("kinds", orList(ITEM_KIND))),
                    m("lockItem", p("item", ITEM)),
                    m("lockItem", p("item", ITEM), p("kinds", orList(ITEM_KIND))),
                    m("lockBlocks", p("blocks", orList(BLOCK))),
                    m("lockBlocks", p("blocks", orList(BLOCK)), p("kinds", orList(BLOCK_KIND))),
                    m("lockBlock", p("block", BLOCK)),
                    m("lockBlock", p("block", BLOCK), p("kinds", orList(BLOCK_KIND))),
                    m("lockActions", p("actions", orList(ACTION))),
                    m("lockAction", p("action", ACTION)),
                    m("lockBrewing", p("ingredient", ITEM)),
                    m("lockBrewing", p("ingredient", ITEM), p("input", POTION), p("output", POTION)),
                    m("fireEvent", p("names", "string | string[]")),
                    m("effect", p("effect", EFFECT)))),
            Map.entry(TreeBuilderJS.class, List.of(
                    m("name", p("name")),
                    m("displayName", p("name")),
                    m("icon", p("item", "Special.Item | " + ANY_STRING)),
                    m("enabled", p("enabled")),
                    m("dependencies", p("treeIds", orList(TREE))))),
            Map.entry(DefineEventJS.class, List.of(
                    m("tree", p("id", TREE)),
                    m("node", p("id", NODE)),
                    m("remove", p("nodeId", NODE)),
                    m("removeTree", p("treeId", TREE)),
                    m("lab", p("id", "Special.Block | " + ANY_STRING)),
                    m("bench", p("id", "Special.Block | " + ANY_STRING)),
                    m("sciencePack", p("id", PACK)))),
            Map.entry(LabDefineBuilderJS.class, List.of(
                    m("packSlots", p("layout", PACK_SLOTS)),
                    m("packSlots", p("mode", "\"generic\""), p("count")))),
            Map.entry(BenchDefineBuilderJS.class, List.of(
                    m("packs", p("packIds", orList(PACK))),
                    m("packSlots", p("layout", PACK_SLOTS)),
                    m("packSlots", p("mode", "\"generic\""), p("count")))),
            Map.entry(SciencePackDefineBuilderJS.class, List.of(
                    m("item", p("item", "Special.Item | `#${Special.ItemTag}` | " + ANY_STRING)),
                    m("tree", p("treeId", TREE)))),
            Map.entry(SciencePackItemBuilder.class, List.of(
                    m("tier", p("tier")),
                    m("tree", p("treeId", TREE)))),
            Map.entry(MachineBlockBuilder.class, MACHINE),
            Map.entry(LabBlockBuilder.class, LAB),
            Map.entry(BenchBlockBuilder.class, BENCH),
            Map.entry(ResearchLibJS.class, List.of(
                    m("isRecipeUnlocked", p("player"), p("recipeId", "Special.RecipeId | " + ANY_STRING)),
                    m("isRecipeUnlockedForScope", p("contextPlayer"), p("scopeKey"), p("recipeId", "Special.RecipeId | " + ANY_STRING)),
                    m("isNodeUnlocked", p("player"), p("nodeId", NODE)),
                    m("getNodeProgress", p("player"), p("nodeId", NODE)),
                    m("isActionLocked", p("player"), p("actionId", ACTION)),
                    m("getScopeKey", p("player")))));

    public static final List<Class<?>> SELF_RETURNING = List.of(
            MachineBlockBuilder.class, LabBlockBuilder.class, BenchBlockBuilder.class, SciencePackItemBuilder.class);

    public static Set<Class<?>> documentedClasses() {
        Set<Class<?>> out = new LinkedHashSet<>(METHODS.keySet());
        out.addAll(SELF_RETURNING);
        return out;
    }

    public static Set<String> selfReturningMethods(Class<?> clazz) {
        Set<String> out = new HashSet<>();
        if (!SELF_RETURNING.contains(clazz)) {
            return out;
        }
        for (java.lang.reflect.Method method : clazz.getMethods()) {
            Class<?> returns = method.getReturnType();
            if (!Modifier.isStatic(method.getModifiers())
                    && BuilderBase.class.isAssignableFrom(returns)
                    && returns.isAssignableFrom(clazz)) {
                out.add(method.getName() + "/" + method.getParameterCount());
            }
        }
        return out;
    }

    /**
     * Alias name (without the {@code Special.} prefix) -&gt; TypeScript type. Reads the loaded research
     * data, so dump with a world open.
     */
    public static Map<String, String> declarations() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("ResearchLibItemSelector",
                "Special.Item | `#${Special.ItemTag}` | `@${Special.Mod}` | \"*\" | " + ANY_STRING);
        out.put("ResearchLibBlockSelector",
                "Special.Block | `#${Special.BlockTag}` | `@${Special.Mod}` | \"*\" | " + ANY_STRING);
        out.put("ResearchLibRecipeFilterObject", "{"
                + "id?: Special.RecipeId | " + ANY_STRING + ", "
                + "type?: " + s("RecipeType") + ", "
                + "mod?: Special.Mod | " + ANY_STRING + ", "
                + "output?: " + ITEM + ", "
                + "input?: " + ITEM + ", "
                + "group?: string, "
                + "not?: " + RECIPE + ", "
                + "or?: " + RECIPE + "[], "
                + "and?: " + RECIPE + "[], "
                + "lock_group?: " + s("RecipeLockGroup")
                + "}");
        out.put("ResearchLibPackSlots", "\"dedicated\" | (" + PACK + " | \"generic\")[]");
        out.put("ResearchLibItemLockKind", "\"use\" | \"pickup\" | \"equip\" | \"tool\" | \"install\"");
        out.put("ResearchLibBlockLockKind", "\"place\" | \"break\" | \"use\"");
        out.put("ResearchLibRecipeFilter",
                "Special.RecipeId | \"*\" | " + s("RecipeFilterObject") + " | " + RECIPE + "[] | " + ANY_STRING);
        out.put("ResearchLibRecipeType", literals(BuiltInRegistries.RECIPE_TYPE.keySet()));
        out.put("ResearchLibPotion", literals(BuiltInRegistries.POTION.keySet()));

        TreeSet<ResourceLocation> actions = new TreeSet<>(BuiltinActions.ids());
        actions.addAll(ResearchActionIndex.gatedActionIds());
        out.put("ResearchLibAction", literals(actions));
        out.put("ResearchLibPack", literals(ResearchDataManager.conversions().keySet()));
        out.put("ResearchLibTreeId", literals(ResearchDataManager.trees().keySet()));
        out.put("ResearchLibNodeId", literals(ResearchDataManager.nodes().keySet()));
        out.put("ResearchLibRecipeLockGroup", literals(ResearchDataManager.recipeLockGroups().keySet()));

        List<String> triggers = new ArrayList<>();
        for (ResourceLocation id : new TreeSet<>(ResearchTriggerConditions.typeIds())) {
            triggers.add(id.toString());
            if (id.getNamespace().equals("research_lib")) {
                triggers.add(id.getPath());
            }
        }
        out.put("ResearchLibTriggerType", literalStrings(triggers));
        out.put("ResearchLibEffectType", literals(ResearchUnlockEffects.typeIds()));
        out.put("ResearchLibEffect", "{type: " + s("EffectType") + ", [key: string]: any}");
        return out;
    }

    private static String literals(Collection<ResourceLocation> ids) {
        return literalStrings(new TreeSet<>(ids).stream().map(ResourceLocation::toString).toList());
    }

    private static String literalStrings(Collection<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            sb.append(GSON.toJson(v)).append(" | ");
        }
        return sb.append(ANY_STRING).toString();
    }

    private ResearchLibTypings() {
    }
}
