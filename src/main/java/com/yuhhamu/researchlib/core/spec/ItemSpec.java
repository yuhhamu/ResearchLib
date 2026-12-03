package com.yuhhamu.researchlib.core.spec;

import com.mojang.serialization.DataResult;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * §96 (2026-12-03, ユーザー指示「レシピの指定方法やその他の指定方法はKubeJSでの指定に倣って作成してください」):
 * an item / block / entity selector written the way KubeJS writes one.
 *
 * <ul>
 *   <li>{@code minecraft:stone} - one id</li>
 *   <li>{@code #forge:ingots} - a tag</li>
 *   <li>{@code @create} - every entry of a mod (namespace)</li>
 *   <li>{@code /^minecraft:.*_planks$/} - a regular expression on the id</li>
 *   <li>{@code *} - everything</li>
 * </ul>
 * A KubeJS count prefix ({@code 2x minecraft:stone}) is accepted and ignored.
 */
public record ItemSpec(Kind kind, String value, Optional<Pattern> pattern) {

    public enum Kind { ID, TAG, MOD, REGEX, ANY }

    /** Parses one selector; a malformed one is a {@link DataResult} error rather than an exception. */
    public static DataResult<ItemSpec> parse(String raw) {
        if (raw == null) {
            return DataResult.error(() -> "empty selector");
        }
        String s = raw.trim();
        // KubeJS "2x minecraft:stone" / "2 minecraft:stone": the count means nothing for a lock.
        s = s.replaceFirst("^\\d+x?\\s+", "");
        if (s.isEmpty()) {
            return DataResult.error(() -> "empty selector");
        }
        if (s.equals("*")) {
            return DataResult.success(new ItemSpec(Kind.ANY, s, Optional.empty()));
        }
        if (s.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(s.substring(1));
            String finalS = s;
            return id == null ? DataResult.error(() -> "invalid tag: " + finalS)
                    : DataResult.success(new ItemSpec(Kind.TAG, id.toString(), Optional.empty()));
        }
        if (s.startsWith("@")) {
            String mod = s.substring(1);
            String finalS = s;
            return mod.matches("[a-z0-9_.-]+") ? DataResult.success(new ItemSpec(Kind.MOD, mod, Optional.empty()))
                    : DataResult.error(() -> "invalid mod id: " + finalS);
        }
        if (s.length() >= 2 && s.startsWith("/") && s.lastIndexOf('/') > 0) {
            int end = s.lastIndexOf('/');
            String body = s.substring(1, end);
            String flags = s.substring(end + 1);
            try {
                Pattern p = Pattern.compile(body, flags.contains("i") ? Pattern.CASE_INSENSITIVE : 0);
                return DataResult.success(new ItemSpec(Kind.REGEX, s, Optional.of(p)));
            } catch (PatternSyntaxException e) {
                String finalS = s;
                return DataResult.error(() -> "invalid regex " + finalS + ": " + e.getDescription());
            }
        }
        ResourceLocation id = ResourceLocation.tryParse(s);
        String finalS = s;
        return id == null ? DataResult.error(() -> "invalid id: " + finalS)
                : DataResult.success(new ItemSpec(Kind.ID, id.toString(), Optional.empty()));
    }

    /** True for a plain id - the only form that needs no registry or tag lookup. */
    public boolean isPlainId() {
        return kind == Kind.ID;
    }

    /** Does {@code id} (with its holder, for tag checks) match? */
    public <T> boolean matches(ResourceLocation id, Holder<T> holder, ResourceKey<? extends Registry<T>> registryKey) {
        return switch (kind) {
            case ANY -> true;
            case ID -> id.toString().equals(value);
            case MOD -> id.getNamespace().equals(value);
            case REGEX -> pattern.get().matcher(id.toString()).find();
            case TAG -> holder != null && holder.is(TagKey.create(registryKey, new ResourceLocation(value)));
        };
    }

    /** Every id in {@code registry} this selector stands for. A plain id is returned as-is, even if unregistered. */
    public <T> List<ResourceLocation> resolve(Registry<T> registry) {
        if (kind == Kind.ID) {
            return List.of(new ResourceLocation(value));
        }
        List<ResourceLocation> out = new ArrayList<>();
        if (kind == Kind.TAG) {
            TagKey<T> tag = TagKey.create(registry.key(), new ResourceLocation(value));
            registry.getTag(tag).ifPresent(set -> set.forEach(h -> h.unwrapKey().ifPresent(k -> out.add(k.location()))));
            return out;
        }
        for (ResourceLocation id : registry.keySet()) {
            if (matches(id, null, registry.key())) {
                out.add(id);
            }
        }
        return out;
    }

    @Override
    public String toString() {
        return switch (kind) {
            case TAG -> "#" + value;
            case MOD -> "@" + value;
            default -> value;
        };
    }
}
