package com.yuhhamu.researchlib.core.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.yuhhamu.researchlib.core.data.PackSlotLayout;

final class PackSlotsArg {

    static JsonElement of(Object layout) {
        if (layout instanceof CharSequence cs) {
            String s = cs.toString();
            if (PackSlotLayout.GENERIC.equals(s)) {
                throw new IllegalArgumentException("packSlots('generic') needs a count: packSlots('generic', 6)");
            }
            return check(new JsonPrimitive(s));
        }
        return check(Json.of(layout));
    }

    static JsonElement of(String mode, int count) {
        if (!PackSlotLayout.GENERIC.equals(mode)) {
            throw new IllegalArgumentException("packSlots(mode, count): mode must be 'generic', got '" + mode + "'");
        }
        JsonObject obj = new JsonObject();
        obj.addProperty(PackSlotLayout.GENERIC, count);
        return check(obj);
    }

    private static JsonElement check(JsonElement json) {
        PackSlotLayout.parse(json).getOrThrow(false, msg -> {
            throw new IllegalArgumentException(msg);
        });
        return json;
    }

    private PackSlotsArg() {
    }
}
