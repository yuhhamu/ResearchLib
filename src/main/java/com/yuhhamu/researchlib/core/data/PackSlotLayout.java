package com.yuhhamu.researchlib.core.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public record PackSlotLayout(Kind kind, int genericCount, List<Optional<ResourceLocation>> entries) {

    public enum Kind { DEDICATED, GENERIC, LIST }

    public static final String GENERIC = "generic";
    public static final String DEDICATED = "dedicated";
    public static final int MAX_SLOTS = 64;

    public static final PackSlotLayout DEDICATED_LAYOUT = new PackSlotLayout(Kind.DEDICATED, 0, List.of());

    public static PackSlotLayout generic(int count) {
        return new PackSlotLayout(Kind.GENERIC, count, List.of());
    }

    public static final Codec<PackSlotLayout> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            dynamic -> parse(dynamic.convert(JsonOps.INSTANCE).getValue()),
            layout -> new Dynamic<>(JsonOps.INSTANCE, layout.toJson()));

    public static DataResult<PackSlotLayout> parse(JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return DataResult.success(DEDICATED_LAYOUT);
        }
        if (json.isJsonPrimitive()) {
            String s = json.getAsString();
            if (DEDICATED.equals(s)) {
                return DataResult.success(DEDICATED_LAYOUT);
            }
            return DataResult.error(() -> "pack_slots: expected \"dedicated\", { \"generic\": n } or a list, got \"" + s + "\"");
        }
        if (json.isJsonObject()) {
            JsonObject obj = json.getAsJsonObject();
            if (!obj.has(GENERIC) || !obj.get(GENERIC).isJsonPrimitive() || !obj.getAsJsonPrimitive(GENERIC).isNumber()) {
                return DataResult.error(() -> "pack_slots: an object needs \"generic\": <number of slots>");
            }
            int n = obj.get(GENERIC).getAsInt();
            if (n < 1 || n > MAX_SLOTS) {
                return DataResult.error(() -> "pack_slots: generic slot count must be 1.." + MAX_SLOTS + ", got " + n);
            }
            return DataResult.success(generic(n));
        }
        JsonArray array = json.getAsJsonArray();
        if (array.isEmpty() || array.size() > MAX_SLOTS) {
            return DataResult.error(() -> "pack_slots: a list needs 1.." + MAX_SLOTS + " entries");
        }
        List<Optional<ResourceLocation>> entries = new ArrayList<>(array.size());
        for (JsonElement e : array) {
            if (!e.isJsonPrimitive()) {
                return DataResult.error(() -> "pack_slots: list entries are \"generic\" or a science pack id");
            }
            String s = e.getAsString();
            if (GENERIC.equals(s)) {
                entries.add(Optional.empty());
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id == null) {
                return DataResult.error(() -> "pack_slots: '" + s + "' is neither \"generic\" nor a science pack id");
            }
            entries.add(Optional.of(id));
        }
        return DataResult.success(new PackSlotLayout(Kind.LIST, 0, List.copyOf(entries)));
    }

    public JsonElement toJson() {
        return switch (kind) {
            case DEDICATED -> new JsonPrimitive(DEDICATED);
            case GENERIC -> {
                JsonObject obj = new JsonObject();
                obj.addProperty(GENERIC, genericCount);
                yield obj;
            }
            case LIST -> {
                JsonArray array = new JsonArray();
                entries.forEach(e -> array.add(e.map(ResourceLocation::toString).orElse(GENERIC)));
                yield array;
            }
        };
    }
}
