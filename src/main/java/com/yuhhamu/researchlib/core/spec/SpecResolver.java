package com.yuhhamu.researchlib.core.spec;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * §96: turns KubeJS-style selectors ({@link RecipeFilter}, {@link ItemSpec}) into concrete ids.
 *
 * <p>Tags are only bound to the registries once a data reload has fully finished, and recipe
 * filters need the server's recipe manager, so the real resolution happens from
 * {@code LockIndices#rebuildAll} (server start, login, {@code /reload}) via {@link #prepare}. Until
 * then a plain id still resolves to itself (that is all the codec-time validation needs) and
 * nothing is cached.</p>
 */
public final class SpecResolver {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile MinecraftServer server;
    private static final Map<RecipeFilter, List<ResourceLocation>> RECIPES = new ConcurrentHashMap<>();
    private static final Map<List<ItemSpec>, List<ResourceLocation>> ITEMS = new ConcurrentHashMap<>();
    private static final Map<List<ItemSpec>, List<ResourceLocation>> BLOCKS = new ConcurrentHashMap<>();

    /** Called before the lock indices are rebuilt: binds the current server and drops every cached result. */
    public static void prepare(MinecraftServer current) {
        server = current;
        RECIPES.clear();
        ITEMS.clear();
        BLOCKS.clear();
    }

    /** Called when the server stops, so a later singleplayer world never sees this one's recipes. */
    public static void reset() {
        prepare(null);
    }

    public static List<ResourceLocation> recipes(RecipeFilter filter) {
        if (filter.plainIds().isPresent()) {
            return filter.plainIds().get();
        }
        MinecraftServer s = server;
        if (s == null) {
            return List.of();
        }
        return RECIPES.computeIfAbsent(filter, f -> {
            List<ResourceLocation> out = new ArrayList<>();
            for (Recipe<?> recipe : s.getRecipeManager().getRecipes()) {
                try {
                    if (f.test(recipe, s.registryAccess())) {
                        out.add(recipe.getId());
                    }
                } catch (RuntimeException e) {
                    // A modded recipe whose getResultItem/getIngredients throws must not take the
                    // whole index down - it simply does not match.
                    LOGGER.debug("research_lib: recipe filter {} skipped {}: {}", f, recipe.getId(), e.toString());
                }
            }
            if (out.isEmpty()) {
                LOGGER.warn("research_lib: recipe filter {} matches no recipe", f);
            }
            return List.copyOf(out);
        });
    }

    public static List<ResourceLocation> items(List<ItemSpec> specs) {
        return resolve(specs, BuiltInRegistries.ITEM, ITEMS);
    }

    public static List<ResourceLocation> blocks(List<ItemSpec> specs) {
        return resolve(specs, BuiltInRegistries.BLOCK, BLOCKS);
    }

    private static <T> List<ResourceLocation> resolve(List<ItemSpec> specs, Registry<T> registry,
                                                      Map<List<ItemSpec>, List<ResourceLocation>> cache) {
        if (specs.stream().allMatch(ItemSpec::isPlainId)) {
            return specs.stream().map(s -> new ResourceLocation(s.value())).toList();
        }
        if (server == null) {
            return compute(specs, registry); // not cached: tags may not be bound yet
        }
        return cache.computeIfAbsent(specs, s -> compute(s, registry));
    }

    private static <T> List<ResourceLocation> compute(List<ItemSpec> specs, Registry<T> registry) {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        for (ItemSpec spec : specs) {
            List<ResourceLocation> ids = spec.resolve(registry);
            if (ids.isEmpty() && server != null) {
                LOGGER.warn("research_lib: selector {} matches nothing in {}", spec, registry.key().location());
            }
            out.addAll(ids);
        }
        return List.copyOf(out);
    }

    private SpecResolver() {
    }
}
