package com.yuhhamu.researchlib.core.spec;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.yuhhamu.researchlib.core.data.RecipeLockGroup;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;

/**
 * §96: a recipe selector written like a KubeJS {@code RecipeFilter}.
 *
 * <ul>
 *   <li>a string: a recipe id ({@code "minecraft:blast_furnace"}), a regex on the id
 *       ({@code "/^minecraft:.*_bed$/"}) or {@code "*"} for every recipe</li>
 *   <li>an object - every key must match: {@code id}, {@code type} (recipe type, e.g.
 *       {@code "minecraft:smelting"}), {@code mod} (namespace of the recipe id), {@code output} /
 *       {@code input} (item selectors, see {@link ItemSpec}), {@code group} (recipe book group),
 *       {@code not} (a nested filter), {@code or} (a list of filters, any), {@code and} (a list of filters, all). ResearchLib adds
 *       {@code lock_group} (a {@code research_lib:recipe_lock_group} id)</li>
 *   <li>an array: any of the filters</li>
 * </ul>
 * Equality is by the source JSON, so two nodes writing the same filter lock the same thing.
 */
public final class RecipeFilter {

    private final JsonElement source;
    private final BiPredicate<Recipe<?>, RegistryAccess> test;
    /** Non-empty only when the filter is nothing but recipe ids - those need no recipe manager. */
    private final Optional<List<ResourceLocation>> plainIds;

    private RecipeFilter(JsonElement source, BiPredicate<Recipe<?>, RegistryAccess> test, Optional<List<ResourceLocation>> plainIds) {
        this.source = source;
        this.test = test;
        this.plainIds = plainIds;
    }

    public JsonElement source() {
        return source.deepCopy();
    }

    public Optional<List<ResourceLocation>> plainIds() {
        return plainIds;
    }

    public boolean test(Recipe<?> recipe, RegistryAccess access) {
        return test.test(recipe, access);
    }

    public static DataResult<RecipeFilter> parse(JsonElement json) {
        try {
            Compiled c = compile(json);
            return DataResult.success(new RecipeFilter(json.deepCopy(), c.test, c.ids));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "invalid recipe filter " + json + ": " + e.getMessage());
        }
    }

    private record Compiled(BiPredicate<Recipe<?>, RegistryAccess> test, Optional<List<ResourceLocation>> ids) {
    }

    private static Compiled compile(JsonElement json) {
        if (json == null || json.isJsonNull()) {
            throw new IllegalArgumentException("empty filter");
        }
        if (json.isJsonPrimitive()) {
            String s = json.getAsString().trim();
            if (s.equals("*")) {
                return new Compiled((r, a) -> true, Optional.empty());
            }
            if (s.startsWith("/")) {
                ItemSpec regex = spec(s);
                return new Compiled((r, a) -> regex.pattern().get().matcher(r.getId().toString()).find(), Optional.empty());
            }
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id == null) {
                throw new IllegalArgumentException("invalid recipe id '" + s + "'");
            }
            return new Compiled((r, a) -> r.getId().equals(id), Optional.of(List.of(id)));
        }
        if (json.isJsonArray()) {
            JsonArray array = json.getAsJsonArray();
            if (array.isEmpty()) {
                throw new IllegalArgumentException("empty list");
            }
            List<BiPredicate<Recipe<?>, RegistryAccess>> any = new ArrayList<>();
            List<ResourceLocation> ids = new ArrayList<>();
            boolean allIds = true;
            for (JsonElement el : array) {
                Compiled c = compile(el);
                any.add(c.test);
                if (c.ids.isPresent()) {
                    ids.addAll(c.ids.get());
                } else {
                    allIds = false;
                }
            }
            return new Compiled((r, a) -> any.stream().anyMatch(p -> p.test(r, a)),
                    allIds ? Optional.of(List.copyOf(ids)) : Optional.empty());
        }
        JsonObject obj = json.getAsJsonObject();
        if (obj.size() == 0) {
            throw new IllegalArgumentException("empty object");
        }
        List<BiPredicate<Recipe<?>, RegistryAccess>> all = new ArrayList<>();
        Optional<List<ResourceLocation>> ids = Optional.empty();
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            String key = e.getKey();
            JsonElement v = e.getValue();
            switch (key) {
                case "id" -> {
                    Compiled c = compile(v);
                    all.add(c.test);
                    if (obj.size() == 1) {
                        ids = c.ids;
                    }
                }
                case "type" -> {
                    ResourceLocation type = id(v, "type");
                    all.add((r, a) -> type.equals(BuiltInRegistries.RECIPE_TYPE.getKey(r.getType())));
                }
                case "mod" -> {
                    String mod = v.getAsString();
                    all.add((r, a) -> r.getId().getNamespace().equals(mod));
                }
                case "group" -> {
                    String group = v.getAsString();
                    all.add((r, a) -> group.equals(r.getGroup()));
                }
                case "output" -> {
                    ItemSpec out = spec(v.getAsString());
                    all.add((r, a) -> itemMatches(out, r.getResultItem(a)));
                }
                case "input" -> {
                    ItemSpec in = spec(v.getAsString());
                    all.add((r, a) -> {
                        for (Ingredient ingredient : r.getIngredients()) {
                            for (ItemStack stack : ingredient.getItems()) {
                                if (itemMatches(in, stack)) {
                                    return true;
                                }
                            }
                        }
                        return false;
                    });
                }
                case "not" -> {
                    Compiled c = compile(v);
                    all.add((r, a) -> !c.test.test(r, a));
                }
                case "or" -> all.add(compile(v.isJsonArray() ? v : wrap(v)).test);
                case "and" -> {
                    JsonArray parts = v.isJsonArray() ? v.getAsJsonArray() : wrap(v);
                    if (parts.isEmpty()) {
                        throw new IllegalArgumentException("'and' needs at least one filter");
                    }
                    List<BiPredicate<Recipe<?>, RegistryAccess>> every = new ArrayList<>();
                    for (JsonElement part : parts) {
                        every.add(compile(part).test);
                    }
                    all.add((r, a) -> every.stream().allMatch(p -> p.test(r, a)));
                }
                case "lock_group" -> {
                    ResourceLocation groupId = id(v, "lock_group");
                    RecipeLockGroup group = ResearchDataManager.recipeLockGroups().get(groupId);
                    if (group == null) {
                        throw new IllegalArgumentException("unknown recipe_lock_group '" + groupId + "'");
                    }
                    List<ResourceLocation> members = List.copyOf(group.values());
                    all.add((r, a) -> members.contains(r.getId()));
                    if (obj.size() == 1) {
                        ids = Optional.of(members);
                    }
                }
                default -> throw new IllegalArgumentException("unknown key '" + key
                        + "' (use id, type, mod, group, output, input, not, or, and, lock_group)");
            }
        }
        return new Compiled((r, a) -> all.stream().allMatch(p -> p.test(r, a)), ids);
    }

    private static JsonArray wrap(JsonElement v) {
        JsonArray a = new JsonArray();
        a.add(v);
        return a;
    }

    private static ResourceLocation id(JsonElement v, String key) {
        ResourceLocation id = v.isJsonPrimitive() ? ResourceLocation.tryParse(v.getAsString()) : null;
        if (id == null) {
            throw new IllegalArgumentException("'" + key + "' must be an id, got " + v);
        }
        return id;
    }

    private static ItemSpec spec(String s) {
        return ItemSpec.parse(s).getOrThrow(false, msg -> {
            throw new IllegalArgumentException(msg);
        });
    }

    static boolean itemMatches(ItemSpec spec, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return spec.matches(id, BuiltInRegistries.ITEM.wrapAsHolder(item), Registries.ITEM);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof RecipeFilter f && f.source.equals(source);
    }

    @Override
    public int hashCode() {
        return source.hashCode();
    }

    @Override
    public String toString() {
        return source.toString();
    }
}
