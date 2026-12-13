package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum ItemLockKind {
    USE,
    PICKUP,
    EQUIP,
    TOOL,
    INSTALL;

    public static final Set<ItemLockKind> DEFAULT = Set.copyOf(EnumSet.of(USE, EQUIP, TOOL, INSTALL));

    public static final Codec<ItemLockKind> CODEC = Codec.STRING.comapFlatMap(ItemLockKind::parse, ItemLockKind::id);

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DataResult<ItemLockKind> parse(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        for (ItemLockKind kind : values()) {
            if (kind.id().equals(s)) {
                return DataResult.success(kind);
            }
        }
        return DataResult.error(() -> "unknown item lock kind '" + raw + "' (expected one of: "
                + String.join(", ", Arrays.stream(values()).map(ItemLockKind::id).toList()) + ")");
    }
}
