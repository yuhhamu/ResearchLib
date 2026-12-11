package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum BlockLockKind {
    PLACE,
    BREAK,
    USE;

    public static final Set<BlockLockKind> DEFAULT = Set.copyOf(EnumSet.of(PLACE));

    public static final Codec<BlockLockKind> CODEC = Codec.STRING.comapFlatMap(BlockLockKind::parse, BlockLockKind::id);

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DataResult<BlockLockKind> parse(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        for (BlockLockKind kind : values()) {
            if (kind.id().equals(s)) {
                return DataResult.success(kind);
            }
        }
        return DataResult.error(() -> "unknown block lock kind '" + raw + "' (expected one of: "
                + String.join(", ", Arrays.stream(values()).map(BlockLockKind::id).toList()) + ")");
    }
}
